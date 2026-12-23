import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const PASSED = 0;
const STARTED = 1;
const LEFT_OUT = { '-3': 'ignored', '-4': 'left out because something it needs is missing' };

/** One report per status code. A value can span several lines, a stack trace always does. */
function reportsIn(log) {
  const parts = log.split(/^INSTRUMENTATION_STATUS_CODE: (-?\d+)\r?$/m);
  const reports = [];
  for (let index = 0; index + 1 < parts.length; index += 2) {
    const fields = parts[index].split(/^INSTRUMENTATION_STATUS: /m).slice(1).map((field) => {
      const equals = field.indexOf('=');
      return [field.slice(0, equals), field.slice(equals + 1).trimEnd()];
    });
    reports.push({ code: Number(parts[index + 1]), ...Object.fromEntries(fields) });
  }
  return reports;
}

/**
 * Reads what `adb shell am instrument -r` wrote. The command itself succeeds even after a crash, so
 * a run only counts when it reached its end and every single test passed.
 *
 * @returns {{ expected: number, passed: number, problems: string[] }}
 */
export function readRun(log) {
  const reports = reportsIn(log);
  const expected = Number(reports[0]?.numtests ?? 0);
  const passed = reports.filter(({ code }) => code === PASSED).length;
  const problems = [];
  let running = null;
  for (const report of reports) {
    const test = `${report.class}#${report.test}`;
    running = report.code === STARTED ? test : null;
    if (report.code === STARTED || report.code === PASSED) continue;
    problems.push(LEFT_OUT[report.code] ? `${test} was ${LEFT_OUT[report.code]}` : `${test} failed\n${report.stack ?? ''}`);
  }
  if (running) problems.push(`The app crashed during ${running}`);
  if (expected === 0) problems.push('No test was started');
  const finished = Number(log.match(/^OK \((\d+) tests?\)/m)?.[1] ?? -1);
  if (problems.length === 0 && (finished !== expected || passed !== expected)) {
    problems.push(`Only ${passed} of ${expected} tests were completed`);
  }
  return { expected, passed, problems };
}

function selfTest() {
  const status = (test, code, more = '') =>
    `INSTRUMENTATION_STATUS: class=Example\nINSTRUMENTATION_STATUS: numtests=2\n${more}INSTRUMENTATION_STATUS: test=${test}\nINSTRUMENTATION_STATUS_CODE: ${code}\n`;
  const first = status('first', 1) + status('first', 0);
  const good = first + status('second', 1) + status('second', 0) + 'INSTRUMENTATION_RESULT: stream=\n\nOK (2 tests)\n\nINSTRUMENTATION_CODE: -1\n';
  assert.deepEqual(readRun(good), { expected: 2, passed: 2, problems: [] });

  const trace = 'INSTRUMENTATION_STATUS: stack=AssertionError: no\n\tat Example.second\n';
  assert.deepEqual(readRun(first + status('second', 1) + status('second', -2, trace) + 'FAILURES!!!\n').problems, [
    'Example#second failed\nAssertionError: no\n\tat Example.second',
  ]);
  assert.match(readRun(first + status('second', 1) + 'INSTRUMENTATION_RESULT: shortMsg=Process crashed.\n').problems[0], /crashed during Example#second/);
  assert.match(readRun(good.replace('CODE: 0\nINSTRUMENTATION_RESULT', 'CODE: -4\nINSTRUMENTATION_RESULT')).problems[0], /Example#second was left out/);
  assert.match(readRun(first).problems[0], /Only 1 of 2/);
  assert.match(readRun(good.replace('OK (2 tests)', '')).problems[0], /Only 2 of 2/);
  assert.match(readRun('').problems[0], /No test was started/);
  console.log('The reader of device test logs recognizes success and every kind of failure.');
}

if (process.argv.includes('--self-test')) {
  selfTest();
} else if (process.argv[2]) {
  const { expected, passed, problems } = readRun(readFileSync(process.argv[2], 'utf8'));
  problems.forEach((problem) => console.error(`${problem}\n`));
  console.log(`${passed} of ${expected} device tests passed.`);
  process.exitCode = problems.length === 0 ? 0 : 1;
}
