import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import fs from 'node:fs'
import path from 'node:path'
import { spawnSync } from 'node:child_process'
import test from 'node:test'
import { runInNewContext } from 'node:vm'
import { parseDocument } from '../../../frontend/node_modules/yaml/dist/index.js'

const root = path.resolve(import.meta.dirname, '../../..')
const fixtureRoot = path.join(root, 'backend/build/tmp/inline-deployment-fixtures')
const expected = 'a'.repeat(40)
const previous = 'b'.repeat(40)
const unrelated = 'c'.repeat(40)
const backend = parseDocument(fs.readFileSync(path.join(root, '.github/workflows/deploy-backend.yml'), 'utf8')).toJS()
const frontend = parseDocument(fs.readFileSync(path.join(root, '.github/workflows/deploy-frontend.yml'), 'utf8')).toJS()
const shellPath = (value) => process.platform === 'win32'
  ? value.replaceAll('\\', '/').replace(/^([A-Za-z]):/, (_, drive) => `/${drive.toLowerCase()}`)
  : value

function fixture(t, runAttempt = 1) {
  fs.mkdirSync(fixtureRoot, { recursive: true })
  const directory = fs.mkdtempSync(path.join(fixtureRoot, 'case-'))
  t.after(() => {
    assert.ok(path.resolve(directory).startsWith(`${path.resolve(fixtureRoot)}${path.sep}`))
    fs.rmSync(directory, { recursive: true, force: true })
  })
  const write = (file, value) => {
    const target = path.join(directory, file)
    fs.mkdirSync(path.dirname(target), { recursive: true })
    fs.writeFileSync(target, value, 'utf8')
  }
  const read = (file) => fs.readFileSync(path.join(directory, file), 'utf8')
  fs.mkdirSync(path.join(directory, 'opt-app'))
  write('app/app.jar', 'previous jar')
  write('process-state', 'active')
  write('runtime-sha', previous)
  const staging = `tmp/noviis-backend-${expected}-7-${runAttempt}`
  write(`${staging}/app.jar`, 'new jar')
  write(`${staging}/RELEASE_METADATA`, `commit_sha=${expected}\nrun_id=7\nrun_number=3\nrun_attempt=1\n`)
  const checksum = () => write(`${staging}/SHA256SUMS`, ['app.jar', 'RELEASE_METADATA'].map((name) =>
    `${createHash('sha256').update(read(`${staging}/${name}`)).digest('hex')}  ${name}\n`,
  ).join(''))
  checksum()
  write('www/app/.noviis-release', expected)
  write('www/app/index.html', 'new frontend')
  write('www/app.rollback-7-1/.noviis-release', `${previous}\r\n`)
  write('www/app.rollback-7-1/index.html', 'previous frontend')
  return { directory, write, read, staging, checksum }
}

// Only filesystem commands inside the isolated fixture execute. Service and HTTP
// operations are functions, so no sudo, systemd, deployment host or network is used.
const mocks = `
export PATH=/usr/bin:/bin:$PATH
${process.platform === 'win32' ? `
# Git Bash cannot apply POSIX modes to NTFS directories. CI exercises real install.
install() { if [ "$1" = -d ]; then mkdir -p "$4"; else command install "$@"; fi; }
python3() { python "$@"; }
` : ''}
sudo() {
  if [ "$1" = systemctl ]; then
    case "$2" in
      stop)
        [ "\${MOCK_STOP_FAIL:-false}" != true ] || return 1
        if [ "\${MOCK_RECOVERY_STOP_FAIL:-false}" = true ] && [ "$(cat "$FIXTURE/app/app.jar")" = 'new jar' ]; then return 1; fi
        printf inactive > "$FIXTURE/process-state"
        if [ "\${MOCK_STOP_PARTIAL_FAILURE:-false}" = true ] && [ ! -f "$FIXTURE/stop-failed" ]; then
          printf failed > "$FIXTURE/stop-failed"
          return 1
        fi
        return 0 ;;
      show)
        if [ "$4" = --property=ExecStart ]; then
          [ -f "$FIXTURE/unit-reloaded" ] || return 1
          [ "\${MOCK_JVM_MITIGATION_MISSING:-false}" != true ] || return 0
          printf '{ path=/usr/bin/java ; argv[]=%s ; ignore_errors=no ; start_time=[n/a] }\\n' "\${MOCK_JVM_EXEC_START:-/usr/bin/java -XX:-UseBASE64Intrinsics -jar /opt/app/backend/app.jar}"
        elif [ "$4" = --property=User ]; then
          printf '%s\\n' "\${MOCK_SERVICE_USER:-noviis-app}"
        elif [ "$4" = --property=Group ]; then
          printf '%s\\n' "\${MOCK_SERVICE_GROUP:-noviis-app}"
        elif [ "$4" = --property=ProtectHome ]; then
          printf '%s\\n' "\${MOCK_PROTECT_HOME:-yes}"
        elif [ "$4" = --property=ProtectSystem ]; then
          printf '%s\\n' "\${MOCK_PROTECT_SYSTEM:-strict}"
        elif [ "$4" = --property=ReadWritePaths ]; then
          printf '%s\\n' "\${MOCK_WRITABLE_PATHS-/opt/app/logs /opt/app/uploads}"
        elif [ "$4" = --property=MainPID ]; then
          printf '%s\\n' "\${MOCK_STOP_PID:-0}"
        else
          printf '%s' "$*" > "$FIXTURE/diagnostic-command"
          [ "\${MOCK_DIAGNOSTIC_FAIL:-false}" != true ] || return 1
          printf 'ActiveState=%s\\nExecMainStatus=0\\nNRestarts=0\\n' "$(cat "$FIXTURE/process-state")"
        fi
        return 0 ;;
      is-active)
        [ "\${MOCK_STILL_ACTIVE:-false}" = true ] || [ "$(cat "$FIXTURE/process-state")" = active ]
        return $? ;;
      start)
        if [ "\${MOCK_START_FAIL:-false}" = true ] && [ "$(cat "$FIXTURE/app/app.jar")" != 'previous jar' ]; then
          return 1
        fi
        printf active > "$FIXTURE/process-state"
        if [ "$(cat "$FIXTURE/app/app.jar")" = 'previous jar' ]; then
          printf '%s' "$PREVIOUS_SHA" > "$FIXTURE/runtime-sha"
        else
          printf '%s' "\${MOCK_START_SHA:-$EXPECTED_SHA}" > "$FIXTURE/runtime-sha"
        fi
        return 0 ;;
      daemon-reload) [ "\${MOCK_RELOAD_FAIL:-false}" != true ] || return 1; touch "$FIXTURE/unit-reloaded"; return $? ;;
      *) return 64 ;;
    esac
  fi
  case "$1" in
    install)
      if [ "\${MOCK_PREPARE_FAIL:-false}" = true ] && [ "$5" = "$FIXTURE/app/app.jar.next" ]; then return 1; fi
      "$@" || return $?
      if [ "\${MOCK_PREPARE_CORRUPT:-false}" = true ] && [ "$5" = "$FIXTURE/app/app.jar.next" ]; then
        printf corrupt > "$5"
      fi ;;
    mv)
      [ "\${MOCK_SWAP_FAIL:-false}" != true ] || return 1
      "$@" || return $?
      if [ "\${MOCK_BACKUP_CORRUPT:-false}" = true ]; then
        printf corrupt > "$FIXTURE/app/app.jar.rollback"
        return 1
      fi
      [ "\${MOCK_SWAP_RESULT_FAIL:-false}" != true ] || return 1
      if [ "\${MOCK_SWAP_TERM:-false}" = true ]; then kill -TERM $$; fi ;;
    stat)
      [ "$2" = -c ] && [ "$3" = '%u:%g:%a' ] || return 64
      if [ "$4" = "$FIXTURE/opt-app" ]; then
        printf '%s\\n' "\${MOCK_PARENT_OWNERSHIP:-0:0:755}"
      elif [ "$4" = "$FIXTURE/app" ]; then
        printf '%s\\n' "\${MOCK_BACKEND_OWNERSHIP:-0:0:755}"
      else return 64; fi ;;
    test)
      if [ "$2" = -L ] && [ "$3" = "$FIXTURE/opt-app" ] && [ "\${MOCK_PARENT_SYMLINK:-false}" = true ]; then return 0; fi
      if [ "$2" = -L ] && [ "$3" = "$FIXTURE/app" ] && [ "\${MOCK_BACKEND_SYMLINK:-false}" = true ]; then return 0; fi
      "$@" ;;
    sha256sum|rm|cat|tr|cp) "$@" ;;
    *) return 64 ;;
  esac
}
curl() {
  case "$*" in
    */actuator/health*)
      [ "$(cat "$FIXTURE/process-state")" = active ] || return 22
      if [ "$(cat "$FIXTURE/app/app.jar")" = 'new jar' ]; then
        [ "\${MOCK_HEALTH_FAIL:-false}" != true ] || return 7
        probes=$(cat "$FIXTURE/health-probes" 2>/dev/null || printf 0)
        probes=$((probes + 1))
        printf '%s' "$probes" > "$FIXTURE/health-probes"
        [ "$probes" -gt "\${MOCK_HEALTH_DELAY:-0}" ] || return 7
      fi
      printf '{"status":"UP"}' ;;
    */actuator/info*) printf '{"build":{"commit":"%s"}}' "$(cat "$FIXTURE/runtime-sha")" ;;
    *--resolve*) cat "$FIXTURE/www/app/.noviis-release" ;;
    *) [ "\${MOCK_PUBLIC_FAIL:-false}" != true ] || return 22; cat "$FIXTURE/www/app/.noviis-release" ;;
  esac
}
sleep() { :; }
`

function runStep(f, workflow, idOrName, options = {}) {
  const step = workflow.jobs.deploy.steps.find((item) => item.id === idOrName || item.name === idOrName)
  assert.ok(step?.with?.script, `missing script: ${idOrName}`)
  const base = shellPath(f.directory)
  const script = step.with.script
    .replaceAll('${{ inputs.expected_sha }}', expected)
    .replaceAll('${{ inputs.contract_migration }}', String(options.contract ?? false))
    .replaceAll('${{ inputs.release_metadata_attempt }}', String(options.metadataAttempt ?? 1))
    .replaceAll('${{ github.run_id }}', '7')
    .replaceAll('${{ github.run_number }}', '3')
    .replaceAll('${{ github.run_attempt }}', String(options.runAttempt ?? 1))
    .replaceAll('/tmp/noviis-', `${base}/tmp/noviis-`)
    .replaceAll('/opt/app/backend', `${base}/app`)
    .replaceAll('in /opt/app ', `in ${base}/opt-app `)
    .replaceAll('/var/www', `${base}/www`)
  assert.ok(!script.includes('${{'), 'unresolved workflow expression')
  return spawnSync(process.env.BASH_EXECUTABLE ?? 'bash', ['-s'], {
    cwd: f.directory,
    input: `${mocks}\n${script}`,
    encoding: 'utf8',
    timeout: 15000,
    env: { ...process.env, FIXTURE: base, EXPECTED_SHA: expected, PREVIOUS_SHA: previous, ...options.env },
  })
}

function succeeds(result) {
  assert.equal(result.error, undefined)
  assert.equal(result.status, 0, `${result.stdout}\n${result.stderr}`)
}
function fails(result) {
  assert.equal(result.error, undefined)
  assert.notEqual(result.status, 0, result.stdout)
}

test('backend refuses an unmitigated host JVM before preparing files or stopping the service', (t) => {
  const f = fixture(t)
  const result = runStep(f, backend, 'activate', { env: { MOCK_JVM_MITIGATION_MISSING: 'true' } })
  fails(result)
  assert.match(result.stderr, /Backend JVM mitigation missing/)
  assert.equal(f.read('process-state'), 'active')
  assert.equal(f.read('app/app.jar'), 'previous jar')
  assert.equal(fs.existsSync(path.join(f.directory, 'app/app.jar.next')), false)
})

for (const [name, env] of [
  ['wrong service user', { MOCK_SERVICE_USER: 'ubuntu' }],
  ['wrong service group', { MOCK_SERVICE_GROUP: 'root' }],
  ['home directories exposed', { MOCK_PROTECT_HOME: 'no' }],
  ['system protection weakened', { MOCK_PROTECT_SYSTEM: 'full' }],
  ['extra writable code path', { MOCK_WRITABLE_PATHS: '/opt/app/logs /opt/app/uploads /opt/app/backend' }],
  ['missing writable upload path', { MOCK_WRITABLE_PATHS: '/opt/app/logs' }],
  ['empty writable paths', { MOCK_WRITABLE_PATHS: '' }],
  ['parent directory owned by app', { MOCK_PARENT_OWNERSHIP: '1001:1001:755' }],
  ['backend directory owned by app', { MOCK_BACKEND_OWNERSHIP: '1001:1001:755' }],
  ['parent directory group writable', { MOCK_PARENT_OWNERSHIP: '0:0:775' }],
  ['backend directory group writable', { MOCK_BACKEND_OWNERSHIP: '0:0:775' }],
  ['parent directory symlink', { MOCK_PARENT_SYMLINK: 'true' }],
  ['backend directory symlink', { MOCK_BACKEND_SYMLINK: 'true' }],
]) {
  test(`backend isolation preflight preserves the current service when ${name}`, (t) => {
    const f = fixture(t)
    const result = runStep(f, backend, 'activate', { env })
    fails(result)
    assert.equal(f.read('process-state'), 'active')
    assert.equal(f.read('app/app.jar'), 'previous jar')
    assert.equal(fs.existsSync(path.join(f.directory, 'app/app.jar.next')), false)
    assert.equal(fs.existsSync(path.join(f.directory, 'app/app.jar.rollback')), false)
  })
}

test('backend accepts either ordering of the exact writable paths', (t) => {
  const f = fixture(t)
  succeeds(runStep(f, backend, 'activate', { env: {
    MOCK_WRITABLE_PATHS: '/opt/app/uploads /opt/app/logs',
  } }))
})

test('backend accepts the last JVM option disabling Base64 intrinsics before -jar', (t) => {
  const f = fixture(t)
  succeeds(runStep(f, backend, 'activate', { env: {
    MOCK_JVM_EXEC_START: '/usr/bin/java -XX:+UseBASE64Intrinsics -XX:-UseBASE64Intrinsics -jar /opt/app/backend/app.jar',
  } }))
})

for (const command of [
  '/usr/bin/java -jar /opt/app/backend/app.jar -XX:-UseBASE64Intrinsics',
  '/usr/bin/java -XX:-UseBASE64Intrinsics -XX:+UseBASE64Intrinsics -jar /opt/app/backend/app.jar',
  '/bin/sh -c java -XX:-UseBASE64Intrinsics -jar /opt/app/backend/app.jar',
  '/usr/bin/java @options -XX:-UseBASE64Intrinsics -jar /opt/app/backend/app.jar',
  '/usr/bin/java -XX:-UseBASE64Intrinsics -XX:VMOptionsFile=/etc/noviis/jvm.options -jar /opt/app/backend/app.jar',
  '/usr/bin/java -XX:-UseBASE64Intrinsics -XX:Flags=/etc/noviis/jvm.flags -jar /opt/app/backend/app.jar',
]) {
  test(`backend rejects ineffective JVM mitigation: ${command}`, (t) => {
    const f = fixture(t)
    const result = runStep(f, backend, 'activate', { env: { MOCK_JVM_EXEC_START: command } })
    fails(result)
    assert.match(result.stderr, /Backend JVM mitigation missing/)
    assert.equal(f.read('process-state'), 'active')
    assert.equal(f.read('app/app.jar'), 'previous jar')
    assert.equal(fs.existsSync(path.join(f.directory, 'app/app.jar.next')), false)
  })
}

for (const [name, env] of [
  ['stop command fails', { MOCK_STOP_FAIL: 'true' }],
  ['MainPID remains after stop', { MOCK_STOP_PID: '42' }],
  ['service remains active after stop', { MOCK_STILL_ACTIVE: 'true' }],
]) {
  test(`backend refuses JAR replacement when ${name}`, (t) => {
    const f = fixture(t)
    fails(runStep(f, backend, 'activate', { env }))
    assert.equal(f.read('app/app.jar'), 'previous jar')
    assert.equal(f.read('runtime-sha'), previous)
  })
}

for (const [name, env] of [
  ['new JAR copy fails', { MOCK_PREPARE_FAIL: 'true' }],
  ['prepared JAR digest differs', { MOCK_PREPARE_CORRUPT: 'true' }],
  ['daemon reload fails', { MOCK_RELOAD_FAIL: 'true' }],
]) {
  test(`backend preparation keeps the previous service running when ${name}`, (t) => {
    const f = fixture(t)
    fails(runStep(f, backend, 'activate', { env }))
    assert.equal(f.read('process-state'), 'active')
    assert.equal(f.read('app/app.jar'), 'previous jar')
    assert.equal(f.read('runtime-sha'), previous)
  })
}

for (const [name, env] of [
  ['stop returns failure after stopping', { MOCK_STOP_PARTIAL_FAILURE: 'true' }],
  ['JAR swap fails', { MOCK_SWAP_FAIL: 'true' }],
  ['JAR swap succeeds but reports failure', { MOCK_SWAP_RESULT_FAIL: 'true' }],
  ['termination follows the JAR swap', { MOCK_SWAP_TERM: 'true' }],
]) {
  for (const contract of [false, true]) {
    test(`backend recovers pre-start failure when ${name} (contract=${contract})`, (t) => {
      const f = fixture(t)
      const result = runStep(f, backend, 'activate', { env, contract })
      fails(result)
      assert.equal(f.read('process-state'), 'active')
      assert.equal(f.read('app/app.jar'), 'previous jar')
      assert.equal(f.read('runtime-sha'), previous)
      assert.match(result.stderr, /Previous backend restored and healthy/)
    })
  }
}

for (const contract of [false, true]) {
  test(`backend start command failure respects the contract rollback boundary (contract=${contract})`, (t) => {
    const f = fixture(t)
    fails(runStep(f, backend, 'activate', { env: { MOCK_START_FAIL: 'true' }, contract }))
    assert.equal(f.read('process-state'), contract ? 'inactive' : 'active')
    assert.equal(f.read('app/app.jar'), contract ? 'new jar' : 'previous jar')
  })
}

test('backend recovery rejects a changed backup before restoring any JAR', (t) => {
  const f = fixture(t)
  const result = runStep(f, backend, 'activate', { env: { MOCK_BACKUP_CORRUPT: 'true' } })
  fails(result)
  assert.equal(f.read('process-state'), 'inactive')
  assert.equal(f.read('app/app.jar'), 'new jar')
  assert.match(result.stderr, /Backend recovery failed; operator recovery is required/)
})

test('backend recovery does not replace a JAR when the new process cannot stop', (t) => {
  const f = fixture(t)
  const result = runStep(f, backend, 'activate', {
    env: { MOCK_START_SHA: unrelated, MOCK_RECOVERY_STOP_FAIL: 'true' },
  })
  fails(result)
  assert.equal(f.read('process-state'), 'active')
  assert.equal(f.read('app/app.jar'), 'new jar')
  assert.match(result.stderr, /Backend recovery failed; operator recovery is required/)
})

test('backend without a previous JAR stops a failed first release for operator recovery', (t) => {
  const f = fixture(t)
  fs.unlinkSync(path.join(f.directory, 'app/app.jar'))
  f.write('process-state', 'inactive')
  const result = runStep(f, backend, 'activate', { env: { MOCK_START_FAIL: 'true' } })
  fails(result)
  assert.equal(f.read('process-state'), 'inactive')
  assert.equal(f.read('app/app.jar'), 'new jar')
  assert.match(result.stderr, /No previous backend JAR is available; operator recovery is required/)
})

test('backend activation and independent readback require the running release', (t) => {
  const f = fixture(t)
  const activation = runStep(f, backend, 'activate')
  succeeds(activation)
  assert.match(activation.stdout, new RegExp(`ACTIVATED_SHA=${expected}`))
  succeeds(runStep(f, backend, 'reconcile'))
  f.write('runtime-sha', previous)
  fails(runStep(f, backend, 'reconcile'))
})

test('backend readiness tolerates delayed startup within the existing probe budget', (t) => {
  const f = fixture(t)
  succeeds(runStep(f, backend, 'activate', { env: { MOCK_HEALTH_DELAY: '3' } }))
  assert.equal(f.read('health-probes'), '4')
})

for (const contract of [false, true]) {
  for (const diagnosticsFail of [false, true]) {
    test(`unavailable backend health preserves recovery and exit status (contract=${contract}, diagnosticsFail=${diagnosticsFail})`, (t) => {
      const f = fixture(t)
      const result = runStep(f, backend, 'activate', {
        contract,
        env: { MOCK_HEALTH_FAIL: 'true', MOCK_DIAGNOSTIC_FAIL: String(diagnosticsFail) },
      })
      fails(result)
      assert.equal(result.status, 1)
      assert.match(result.stderr, /health_unavailable after 45 probes/)
      assert.match(result.stderr, /phase=readiness exit=1/)
      assert.equal(f.read('diagnostic-command'), 'systemctl show app --property=ActiveState,SubState,Result,ExecMainCode,ExecMainStatus,NRestarts,MainPID')
      assert.match(result.stderr, diagnosticsFail ? /diagnostics unavailable/ : /ActiveState=active/)
      assert.equal(f.read('process-state'), contract ? 'inactive' : 'active')
      assert.equal(f.read('app/app.jar'), contract ? 'new jar' : 'previous jar')
      assert.doesNotMatch(result.stdout, /ACTIVATED_SHA=/)
    })
  }
}

for (const field of ['commit_sha', 'run_id', 'run_number', 'run_attempt']) {
  test(`backend readback rejects mismatched ${field} even with a valid checksum`, (t) => {
    const f = fixture(t)
    succeeds(runStep(f, backend, 'activate'))
    f.write(`${f.staging}/RELEASE_METADATA`, f.read(`${f.staging}/RELEASE_METADATA`).replace(new RegExp(`${field}=.*`), `${field}=999`))
    f.checksum()
    const result = runStep(f, backend, 'reconcile')
    fails(result)
    assert.match(result.stderr, /phase=artifact/)
    assert.doesNotMatch(result.stdout, /ACTIVATED_SHA=/)
  })
}

test('backend readback uses the producer attempt when consuming an earlier candidate', (t) => {
  const f = fixture(t, 2)
  succeeds(runStep(f, backend, 'activate', { runAttempt: 2 }))
  succeeds(runStep(f, backend, 'reconcile', { runAttempt: 2, metadataAttempt: 1 }))
  fails(runStep(f, backend, 'reconcile', { runAttempt: 2, metadataAttempt: 2 }))
})

test('backend readback rejects corrupted staged metadata', (t) => {
  const f = fixture(t)
  succeeds(runStep(f, backend, 'activate'))
  f.write(`${f.staging}/RELEASE_METADATA`, `${f.read(`${f.staging}/RELEASE_METADATA`)}tampered=true\n`)
  const result = runStep(f, backend, 'reconcile')
  fails(result)
  assert.doesNotMatch(result.stdout, /ACTIVATED_SHA=/)
})

for (const phase of ['service', 'health', 'runtime_identity']) {
  test(`backend readback reports ${phase} failure without publishing success`, (t) => {
    const f = fixture(t)
    succeeds(runStep(f, backend, 'activate'))
    if (phase === 'service') f.write('process-state', 'inactive')
    if (phase === 'runtime_identity') f.write('runtime-sha', unrelated)
    const result = runStep(f, backend, 'reconcile', { env: { MOCK_HEALTH_FAIL: String(phase === 'health') } })
    fails(result)
    assert.match(result.stderr, new RegExp(`phase=${phase}`))
    assert.doesNotMatch(result.stdout, /ACTIVATED_SHA=/)
  })
}

for (const outcome of ['success', 'failure', 'skipped', 'cancelled']) {
  test(`backend activation output requires successful independent readback: ${outcome}`, (t) => {
    const f = fixture(t)
    const step = backend.jobs.deploy.steps.find((item) => item.id === 'activation-result')
    f.write('github-output', '')
    const result = spawnSync(process.env.BASH_EXECUTABLE ?? 'bash', ['-s'], {
      cwd: f.directory, input: step.run, encoding: 'utf8', timeout: 10000,
      env: { ...process.env, EXPECTED_SHA: expected, RECONCILIATION_OUTCOME: outcome, GITHUB_OUTPUT: shellPath(path.join(f.directory, 'github-output')) },
    })
    if (outcome === 'success') succeeds(result)
    else fails(result)
    assert.equal(f.read('github-output'), outcome === 'success' ? `activated_sha=${expected}\n` : '')
  })
}

test('healthy wrong backend revision fails and restores a non-contract release', (t) => {
  const f = fixture(t)
  fails(runStep(f, backend, 'activate', { env: { MOCK_START_SHA: unrelated } }))
  assert.equal(f.read('app/app.jar'), 'previous jar')
  assert.equal(f.read('runtime-sha'), previous)
})

test('contract startup identity failure keeps the new JAR stopped without rollback', (t) => {
  const f = fixture(t)
  fails(runStep(f, backend, 'activate', { contract: true, env: { MOCK_START_SHA: unrelated } }))
  assert.equal(f.read('app/app.jar'), 'new jar')
  assert.equal(f.read('process-state'), 'inactive')
})

function activateFrontend(f, runAttempt, assets = {}) {
  const staging = `tmp/noviis-frontend-${expected}-7-${runAttempt}`
  const archive = `${staging}/frontend-release.tar.gz`
  const source = `source-${runAttempt}`
  f.write(`${staging}/RELEASE_METADATA`, `commit_sha=${expected}\n`)
  f.write(`${source}/.noviis-release`, expected)
  f.write(`${source}/index.html`, `site ${runAttempt}`)
  for (const [name, data] of Object.entries(assets)) f.write(`${source}/${name}`, data)
  succeeds(spawnSync('tar', ['-czf', archive, '-C', source, '.'], { cwd: f.directory, encoding: 'utf8' }))
  const digest = createHash('sha256').update(fs.readFileSync(path.join(f.directory, archive))).digest('hex')
  f.write(`${staging}/SHA256SUMS`, `${digest}  frontend-release.tar.gz\n`)
  return runStep(f, frontend, 'activate', { runAttempt })
}

const retentionState = '.noviis-retired-assets.json'
test('inline activation retains only retired hashed assets for 48 hours without renewing them', (t) => {
  const f = fixture(t)
  const statePath = `www/app/${retentionState}`
  const state = () => JSON.parse(f.read(statePath))
  const first = 'js/index-AbC0_-12.js'
  const next = 'js/index-Be2j3zA1.js'
  const shared = 'assets/components-12345x7Y.css'
  const font = 'fonts/title-qwerty12.woff2'
  const removed = ['js/unhashed.js', 'js/index-12345678.js.map', 'assets/page-12345678.html',
    'service-worker.js', 'board/index.html', 'assets/sub/nested-12345678.css']
  f.write(`www/app/${first}`, 'previous JS')
  fs.utimesSync(path.join(f.directory, 'www/app', first), 0, 0)
  f.write(`www/app/${shared}`, 'previous CSS')
  f.write(`www/app/${font}`, 'font')
  for (const name of removed) f.write(`www/app/${name}`, 'never retain')

  const before = Math.floor(Date.now() / 1000)
  succeeds(activateFrontend(f, 1, { [next]: 'new JS', [shared]: 'new CSS' }))
  assert.equal(f.read('www/app/index.html'), 'site 1')
  assert.equal(f.read(`www/app/${first}`), 'previous JS')
  assert.equal(f.read(`www/app/${next}`), 'new JS')
  assert.equal(f.read(`www/app/${shared}`), 'new CSS')
  assert.equal(f.read(`www/app/${font}`), 'font')
  for (const name of removed) assert.equal(fs.existsSync(path.join(f.directory, 'www/app', name)), false)
  assert.ok(state()[first] >= before)
  assert.deepEqual(state(), { [first]: state()[first], [font]: state()[first] })
  if (process.platform !== 'win32') {
    assert.equal(fs.statSync(path.join(f.directory, statePath)).mode & 0o777, 0o600)
  }

  // Simulate two rollouts with different retirement times. The font returns
  // in the second release, so its next retirement must get a fresh deadline.
  const yesterday = before - 24 * 3600
  f.write(statePath, JSON.stringify({ [first]: yesterday, [font]: yesterday }))
  succeeds(activateFrontend(f, 2, { [font]: 'current font' }))
  assert.equal(state()[first], yesterday)
  assert.equal(state()[font], undefined)
  assert.equal(f.read(`www/app/${font}`), 'current font')
  assert.equal(f.read(`www/app/${shared}`), 'new CSS')
  assert.ok(state()[shared] >= before)
  f.write(statePath, JSON.stringify({ ...state(), [first]: before - 48 * 3600 }))
  succeeds(activateFrontend(f, 3))
  assert.equal(state()[first], undefined)
  assert.equal(fs.existsSync(path.join(f.directory, 'www/app', first)), false)
  assert.equal(f.read(`www/app/${next}`), 'new JS')
  assert.ok(state()[font] >= before)
  assert.equal(f.read(`www/app.rollback-7-3/${first}`), 'previous JS')
})

test('frontend activation refuses a payload-supplied retention manifest before touching the active site', (t) => {
  const f = fixture(t)
  const result = activateFrontend(f, 1, { [retentionState]: '{}' })
  fails(result)
  assert.match(result.stderr, /FileExistsError/)
  assert.equal(f.read('www/app/index.html'), 'new frontend')
})

test('frontend retention does not follow links out of the active site', (t) => {
  const f = fixture(t)
  f.write('outside/app-12345678.js', 'outside')
  const outside = path.join(f.directory, 'outside')
  const js = path.join(f.directory, 'www/app/js')
  if (process.platform === 'win32') {
    fs.mkdirSync(js)
    fs.linkSync(path.join(outside, 'app-12345678.js'), path.join(js, 'app-12345678.js'))
  } else {
    fs.symlinkSync(outside, js)
  }
  const result = activateFrontend(f, 1)
  fails(result)
  assert.match(result.stderr, /Invalid static asset (directory|file)/)
  assert.equal(f.read('www/app/index.html'), 'new frontend')
  assert.equal(f.read('outside/app-12345678.js'), 'outside')
})

test('frontend public readback failure can roll back before activation-result succeeds', (t) => {
  const f = fixture(t)
  fails(runStep(f, frontend, 'reconcile', { env: { MOCK_PUBLIC_FAIL: 'true' } }))
  const rollback = frontend.jobs.deploy.steps.find((step) => step.name === 'Roll back frontend after verification failure')
  assert.equal(rollback.if, "failure() && steps.activate.outcome != 'skipped'")
  succeeds(runStep(f, frontend, rollback.name))
  assert.equal(f.read('www/app/.noviis-release').trim(), previous)
  assert.equal(f.read('www/app/index.html'), 'previous frontend')
})

test('frontend rollback refuses to overwrite a different active release', (t) => {
  const f = fixture(t)
  f.write('www/app/.noviis-release', unrelated)
  fails(runStep(f, frontend, 'Roll back frontend after verification failure'))
  assert.equal(f.read('www/app/.noviis-release'), unrelated)
  assert.equal(f.read('www/app.rollback-7-1/.noviis-release').trim(), previous)
})

test('frontend rollback validates the backup identity before deleting the active release', (t) => {
  const f = fixture(t)
  f.write('www/app.rollback-7-1/.noviis-release', 'invalid')
  fails(runStep(f, frontend, 'Roll back frontend after verification failure'))
  assert.equal(f.read('www/app/.noviis-release'), expected)
})

test('frontend rollback without a previous release leaves the target for operator recovery', (t) => {
  const f = fixture(t)
  const backup = path.resolve(f.directory, 'www/app.rollback-7-1')
  assert.ok(backup.startsWith(`${path.resolve(f.directory)}${path.sep}`))
  fs.rmSync(backup, { recursive: true })
  fails(runStep(f, frontend, 'Roll back frontend after verification failure'))
  assert.equal(f.read('www/app/.noviis-release'), expected)
})

test('persistent public verification failure is reported after restoring the previous frontend', (t) => {
  const f = fixture(t)
  fails(runStep(f, frontend, 'Roll back frontend after verification failure', { env: { MOCK_PUBLIC_FAIL: 'true' } }))
  assert.equal(f.read('www/app/.noviis-release').trim(), previous)
})


const ci = parseDocument(fs.readFileSync(path.join(root, '.github/workflows/ci.yml'), 'utf8')).toJS()
// This job uses only boolean operators, string equality and context access, which
// share JavaScript semantics for these typed fixture values. Evaluate the actual
// workflow expression, retaining explicit status checks for skipped dependencies.
const frontendCandidateCondition = ci.jobs['candidate-frontend'].if
  .replace(/needs\.([a-z][a-z-]*)/g, 'needs["$1"]')
for (const [name, overrides, allowed] of [
  ['joint deployment after verified backend recovery', {}, true],
  ['backend still running', { backendResult: 'in_progress' }, false],
  ['backend failed', { backendResult: 'failure' }, false],
  ['backend cancelled', { backendResult: 'cancelled' }, false],
  ['required backend skipped', { backendResult: 'skipped' }, false],
  ['backend identity missing', { activatedSha: '' }, false],
  ['wrong backend revision', { activatedSha: previous }, false],
  ['frontend-only push', { backendChanged: 'false', backendResult: 'skipped' }, true],
  ['unknown backend scope', { backendChanged: '', backendResult: 'skipped' }, false],
  ['frontend not selected', { frontendChanged: 'false' }, false],
  ['CI gate failed', { gateResult: 'failure' }, false],
  ['CI gate skipped', { gateResult: 'skipped' }, false],
  ['pull request', { event: 'pull_request' }, false],
  ['non-main push', { ref: 'refs/heads/develop' }, false],
  ['cancelled workflow', { cancelled: true }, false],
  ['manual frontend-only ignores cumulative backend scope', { event: 'workflow_dispatch', manualBackend: false, backendResult: 'skipped' }, true],
  ['manual joint deployment after backend', { event: 'workflow_dispatch' }, true],
  ['manual required backend skipped despite unchanged paths', { event: 'workflow_dispatch', backendChanged: 'false', backendResult: 'skipped' }, false],
  ['manual frontend disabled', { event: 'workflow_dispatch', manualFrontend: false }, false],
]) {
  test(`frontend SEO candidate readiness: ${name}`, () => {
    const context = {
      event: 'push', ref: 'refs/heads/main', backendChanged: 'true', frontendChanged: 'true',
      backendResult: 'success', activatedSha: expected, gateResult: 'success', cancelled: false,
      manualBackend: true, manualFrontend: true, ...overrides,
    }
    assert.equal(runInNewContext(frontendCandidateCondition, {
      cancelled: () => context.cancelled,
      github: { event_name: context.event, ref: context.ref, sha: expected },
      inputs: { deploy_backend: context.manualBackend, deploy_frontend: context.manualFrontend },
      needs: {
        changes: { outputs: { backend_deploy: context.backendChanged, frontend_deploy: context.frontendChanged } },
        'ci-gate': { result: context.gateResult },
        'deploy-backend': { result: context.backendResult, outputs: { activated_sha: context.activatedSha } },
      },
    }, { timeout: 1000 }), allowed)
  })
}
const smokeStep = ci.jobs['backend-postgres-migration'].steps.find((step) => step.name === 'Run PostgreSQL application context smoke test')
const smokeReportCheck = smokeStep.run.split("python3 - <<'PY'\n")[1].split('\nPY')[0]
for (const [name, attributes, expectedSuccess] of [
  ['missing report', null, false],
  ['all tests skipped', 'tests="2" skipped="2" failures="0" errors="0"', false],
  ['zero tests', 'tests="0" skipped="0" failures="0" errors="0"', false],
  ['executed successful test', 'tests="2" skipped="1" failures="0" errors="0"', true],
  ['test error', 'tests="2" skipped="0" failures="0" errors="1"', false],
]) {
  test(`PostgreSQL CI report guard: ${name}`, (t) => {
    const f = fixture(t)
    if (attributes !== null) {
      f.write('build/test-results/postgresSmokeTest/TEST-com.weedrice.whiteboard.PostgresApplicationContextSmokeTest.xml', `<testsuite ${attributes}/>`)
    }
    const result = spawnSync(process.platform === 'win32' ? 'python' : 'python3', ['-c', smokeReportCheck], {
      cwd: f.directory, encoding: 'utf8', timeout: 10000,
    })
    if (expectedSuccess) succeeds(result)
    else fails(result)
  })
}
