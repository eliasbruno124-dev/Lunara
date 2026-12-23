package de.lunara.app.ui.onboarding

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.lunara.app.BuildConfig
import de.lunara.app.core.locale.AppLanguage
import de.lunara.app.core.network.InvitationLink
import de.lunara.app.core.network.ServerAddressParser
import de.lunara.app.data.repository.AuthentikLoginResult
import de.lunara.app.data.repository.ConnectionRepository
import de.lunara.app.data.repository.SignInCancelledException
import de.lunara.app.security.limitAccountPasswordInput
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything before the first screen. What is typed here lives in memory only. */
@HiltViewModel
class OnboardingViewModel @Inject constructor(private val connection: ConnectionRepository) : ViewModel(), OnboardingActions {
    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    private val _browser = Channel<Intent>(Channel.CONFLATED)

    /** Sign-in pages to open. The screen that is visible then opens them, also after a rotation. */
    val browser: Flow<Intent> = _browser.receiveAsFlow()

    /** Asked for with a button of its own. After a restart of the app the answer is no. */
    private var createsProviderAccount = false
    private var request: Job? = null

    fun showsLanguage(language: String) {
        require(AppLanguage.isSupported(language))
        _state.update { it.copy(language = language) }
    }

    override fun chooseLocal() = _state.update { it.copy(stage = OnboardingStage.LOCAL, error = null) }

    override fun chooseServer(invited: Boolean) =
        _state.update { it.copy(stage = OnboardingStage.SERVER, invited = invited, error = null) }

    override fun back() {
        val current = _state.value
        // The search for a server can be given up. A sign-in that is on its way cannot be taken back.
        if (current.isBusy && current.stage != OnboardingStage.SERVER) return
        request?.cancel()
        _state.value = when (current.stage) {
            OnboardingStage.ACCOUNT -> current.copy(
                stage = OnboardingStage.SERVER,
                password = "",
                bootstrapToken = "",
                confirmInvitationAs = null,
                error = null,
            )
            else -> current.copy(stage = OnboardingStage.WELCOME, isBusy = false, error = null)
        }
    }

    override fun startLocally() = work({ OnboardingError.GENERIC }) {
        connection.startLocalMode()
        startOver()
    }

    override fun enterServer(address: String) =
        _state.update { it.copy(serverUrl = address, meta = null, authentikGatewayReady = false, error = null) }

    override fun allowHttp(allow: Boolean) = _state.update { it.copy(allowInsecureHttp = allow, error = null) }

    override fun connect() {
        val entered = _state.value
        val invitation = InvitationLink.parse(entered.serverUrl)
        work(::connectionProblem) {
            val address = ServerAddressParser.parse(
                raw = invitation?.server ?: entered.serverUrl,
                allowInsecureHttp = BuildConfig.ALLOW_INSECURE_HTTP && entered.allowInsecureHttp,
            )
            val meta = connection.testAndSaveConnection(address)
            val gatewayReady = authentikJoinPolicy(meta) == AuthentikJoinPolicy.LEGACY_OPTIONAL && connection.hasAuthentikGatewaySession()
            _state.update {
                it.copy(
                    stage = OnboardingStage.ACCOUNT,
                    meta = meta,
                    serverUrl = address.baseUrl,
                    authMode = when {
                        meta.setupRequired -> AuthMode.SETUP
                        invitation != null || it.invited -> AuthMode.JOIN
                        else -> AuthMode.LOGIN
                    },
                    invitationCode = invitation?.code ?: it.invitationCode,
                    authentikGatewayReady = gatewayReady,
                )
            }
        }
    }

    /** A scanned code is an invitation, the address of a server or nothing Lunara knows. */
    fun acceptScan(text: String) {
        val current = _state.value
        val code = InvitationLink.codeFor(current.serverUrl, text)
        if (current.stage == OnboardingStage.ACCOUNT && code != null) return enterInvitationCode(code)
        if (InvitationLink.parse(text) != null) return connectTo(text)
        val address = text.takeIf { "://" in it }
            ?.let { runCatching { ServerAddressParser.parse(it, BuildConfig.ALLOW_INSECURE_HTTP) }.getOrNull() }
        when {
            address == null -> report(OnboardingError.QR_UNKNOWN)
            address.gatewayCredentials != null -> report(OnboardingError.QR_CREDENTIALS)
            else -> connectTo(address.baseUrl)
        }
    }

    private fun connectTo(address: String) {
        enterServer(address)
        connect()
    }

    fun reportBlockedCamera() = report(OnboardingError.QR_CAMERA)

    override fun switchTo(mode: AuthMode) {
        if (mode != AuthMode.JOIN) connection.clearPendingInvitation()
        _state.update { it.copy(authMode = mode, password = "", confirmInvitationAs = null, error = null) }
    }

    override fun enterName(name: String) = _state.update { it.copy(displayName = name, error = null) }
    override fun enterUsername(username: String) = _state.update { it.copy(username = username, error = null) }
    override fun enterPassword(password: String) =
        _state.update { it.copy(password = limitAccountPasswordInput(password), error = null) }
    override fun enterSetupCode(code: String) = _state.update { it.copy(bootstrapToken = code, error = null) }

    /** A pasted link of this server is as good as its code. */
    override fun enterInvitationCode(code: String) = _state.update {
        val link = InvitationLink.parse(code)
        it.copy(
            invitationCode = if (link == null) code else InvitationLink.codeFor(it.serverUrl, code) ?: code,
            confirmInvitationAs = null,
            error = null,
        )
    }

    override fun submit() {
        val form = _state.value
        if (form.isBusy) return
        validateOnboardingForm(form)?.let { return report(it) }
        if (form.confirmInvitationAs != null) return acceptInvitation(form)
        // Where the provider owns the accounts there is no hidden second way in.
        if (!requiresLocalIdentityFields(form)) return
        work({ accountProblem(it, form.authMode, form.meta) }) {
            when (form.authMode) {
                AuthMode.LOGIN -> connection.login(form.username, form.password)
                AuthMode.SETUP -> connection.setup(form.bootstrapToken, form.username, form.displayName, form.password, form.language)
                AuthMode.REGISTER -> connection.register(form.username, form.displayName, form.password, form.language)
                AuthMode.JOIN -> connection.join(
                    invitationCode = requireNotNull(InvitationLink.codeFor(form.serverUrl, form.invitationCode)),
                    username = form.username,
                    displayName = form.displayName,
                    password = form.password,
                    language = form.language,
                )
            }
            startOver()
        }
    }

    private fun acceptInvitation(form: OnboardingUiState) = work(::acceptanceProblem) {
        connection.acceptInvitation(requireNotNull(InvitationLink.codeFor(form.serverUrl, form.invitationCode)))
        startOver()
    }

    override fun useProvider(newAccount: Boolean) {
        val form = _state.value
        val oidc = form.meta?.oidc ?: return
        val invitation = if (usesPrimaryAuthentikIdentity(form.meta) && form.authMode == AuthMode.JOIN) {
            InvitationLink.codeFor(form.serverUrl, form.invitationCode) ?: return report(OnboardingError.INVITATION_CODE)
        } else {
            null
        }
        // An ordinary sign-in must never inherit an invitation that somebody gave up on.
        if (invitation == null) connection.clearPendingInvitation() else connection.rememberPendingInvitation(invitation)
        createsProviderAccount = newAccount
        work({ OnboardingError.OIDC_FAILED }) {
            try {
                _browser.send(connection.authentikAuthorizationIntent(oidc))
            } catch (failure: Exception) {
                connection.clearPendingInvitation()
                throw failure
            }
        }
    }

    fun returnFromBrowser(result: Intent?) {
        val before = _state.value
        val invitation = invitationAfterBrowser(before, connection.pendingInvitationCode())
        val providerOwnsAccounts = invitation != null || usesPrimaryAuthentikIdentity(before.meta)
        val mode = if (invitation != null) AuthMode.JOIN else before.authMode
        work({ providerProblem(it, mode, providerOwnsAccounts) }) {
            val outcome = try {
                connection.authentikLogin(
                    result = result,
                    invitationCode = invitation,
                    preferredLanguage = before.language.uppercase(Locale.ROOT).takeIf { providerOwnsAccounts },
                    createIfMissing = true.takeIf {
                        invitation == null && mode == AuthMode.LOGIN && createsProviderAccount && offersProviderRegistration(before.meta)
                    },
                    allowLegacyGatewayPreparation = !providerOwnsAccounts,
                )
            } catch (failure: Exception) {
                // A failure must not turn a later sign-in into an invitation.
                connection.clearPendingInvitation()
                throw failure
            }
            when (outcome) {
                is AuthentikLoginResult.SignedIn -> startOver()
                is AuthentikLoginResult.InvitationConfirmationRequired -> _state.update {
                    it.copy(
                        stage = OnboardingStage.ACCOUNT,
                        authMode = AuthMode.JOIN,
                        invitationCode = requireNotNull(invitation),
                        confirmInvitationAs = outcome.displayName,
                    )
                }
                AuthentikLoginResult.LegacyGatewayPrepared -> _state.update {
                    if (mode == AuthMode.JOIN && authentikJoinPolicy(before.meta) == AuthentikJoinPolicy.LEGACY_OPTIONAL) {
                        it.copy(authentikGatewayReady = true)
                    } else {
                        it.copy(error = OnboardingError.OIDC_NOT_LINKED)
                    }
                }
            }
        }
    }

    private fun report(problem: OnboardingError) = _state.update { it.copy(error = problem) }

    /** Signed in. Nothing of the form is kept, and the next sign-in starts from the beginning. */
    private fun startOver() {
        createsProviderAccount = false
        _state.update { OnboardingUiState(language = it.language) }
    }

    /** One request at a time. Whatever fails ends on the page it was started from. */
    private fun work(problem: (Throwable) -> OnboardingError, block: suspend () -> Unit) {
        if (_state.value.isBusy) return
        _state.update { it.copy(isBusy = true, error = null) }
        request = viewModelScope.launch {
            try {
                block()
                _state.update { it.copy(isBusy = false) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SignInCancelledException) {
                _state.update { it.copy(isBusy = false) }
            } catch (failure: Exception) {
                _state.update { authenticationFailureState(it, problem(failure)) }
            }
        }
    }
}
