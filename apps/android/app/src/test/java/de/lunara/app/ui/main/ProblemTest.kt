package de.lunara.app.ui.main

import de.lunara.app.R
import de.lunara.app.data.backup.IncorrectBackupPassphraseException
import de.lunara.app.data.backup.InvalidPortableBackupException
import de.lunara.app.data.repository.ApiException
import de.lunara.app.data.repository.SignInCancelledException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException

/** What people read when something goes wrong. The wrong reason sends them looking in the wrong place. */
class ProblemTest {
    @Test
    fun `accepting an invitation`() {
        assertEquals(R.string.invitation_conflict, acceptanceProblem(ApiException(403)))
        assertEquals(R.string.invitation_conflict, acceptanceProblem(ApiException(409)))
        assertEquals(R.string.invitation_failed, acceptanceProblem(ApiException(404)))
        assertEquals(R.string.server_not_reachable, acceptanceProblem(ApiException(503)))
        assertEquals(R.string.server_not_reachable, acceptanceProblem(IOException()))
    }

    @Test
    fun `changing the password`() {
        assertEquals(R.string.password_wrong, passwordProblem(ApiException(403)))
        assertEquals(R.string.change_not_saved, passwordProblem(ApiException(500)))
        assertEquals(R.string.change_not_saved, passwordProblem(IOException()))
    }

    @Test
    fun `signing in again`() {
        assertEquals(null, recoveryProblem(SignInCancelledException()))
        assertEquals(R.string.other_account, recoveryProblem(ApiException(409)))
        assertEquals(R.string.too_many_attempts, recoveryProblem(ApiException(429)))
        assertEquals(R.string.sign_in_failed, recoveryProblem(ApiException(401)))
        assertEquals(R.string.server_not_reachable, recoveryProblem(IOException()))
    }

    @Test
    fun `restoring a backup`() {
        assertEquals(R.string.backup_wrong_passphrase, restoreProblem(IncorrectBackupPassphraseException()))
        assertEquals(R.string.backup_wrong_passphrase, restoreProblem(IllegalArgumentException("Passphrase is too short")))
        assertEquals(R.string.backup_unreadable, restoreProblem(InvalidPortableBackupException()))
        assertEquals(R.string.backup_not_restored, restoreProblem(FileNotFoundException()))
    }
}
