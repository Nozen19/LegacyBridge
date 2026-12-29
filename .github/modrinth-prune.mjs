// Deletes LegacyBridge versions from Modrinth that are older than DELETE_BEFORE.
// Runs in GitHub Actions with MODRINTH_TOKEN supplied from repository secrets.
const API = 'https://api.modrinth.com/v2';
const SLUG = 'legacybridge';
const USER_AGENT = 'Nozen19/LegacyBridge (https://github.com/Nozen19/LegacyBridge)';

let token = (process.env.MODRINTH_TOKEN ?? '').trim();
if ((token.startsWith('"') && token.endsWith('"')) || (token.startsWith("'") && token.endsWith("'"))) {
  token = token.slice(1, -1).trim();
}
token = token.replace(/^Bearer\s+/i, '').trim();

const dryRun = (process.env.DRY_RUN ?? '').toLowerCase() === 'true';
const rawBefore = (process.env.DELETE_BEFORE ?? '0.18.0').trim().replace(/^v/i, '');
// Version IDs that must never be deleted by this cleanup.
const PROTECTED_IDS = new Set(['JbodLApi']);

if (!token) {
  throw new Error('MODRINTH_TOKEN is missing. Add the repository secret MODRINTH_TOKEN with PROJECT_READ, VERSION_READ and VERSION_DELETE scopes.');
}

function parseVersion(value) {
  const clean = String(value ?? '').trim().replace(/^v/i, '');
  const match = /^(\d+)(?:\.(\d+))?(?:\.(\d+))?/.exec(clean);
  if (!match) {
    return null;
  }
  return [Number(match[1]), Number(match[2] ?? 0), Number(match[3] ?? 0)];
}

const target = parseVersion(rawBefore);
if (!target) {
  throw new Error(`DELETE_BEFORE is not a numeric version: ${JSON.stringify(rawBefore)}`);
}

function compare(a, b) {
  for (let i = 0; i < 3; i++) {
    if (a[i] !== b[i]) {
      return a[i] < b[i] ? -1 : 1;
    }
  }
  return 0;
}

async function api(endpoint, init = {}) {
  const response = await fetch(API + endpoint, {
    ...init,
    headers: {
      'User-Agent': USER_AGENT,
      Authorization: `Bearer ${token}`,
      ...(init.headers ?? {}),
    },
  });
  const text = await response.text();
  let json = null;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
  }
  if (!response.ok) {
    const error = new Error(`Modrinth ${init.method ?? 'GET'} ${endpoint} failed with HTTP ${response.status}: ${text.slice(0, 500)}`);
    error.status = response.status;
    throw error;
  }
  return json;
}

function describe(version) {
  const files = (version.files ?? []).map((file) => file.filename).join(', ') || 'no files';
  return `${version.version_number} (id ${version.id}, status ${version.status}, ${files})`;
}

async function main() {
  console.log(`Deleting versions older than ${rawBefore}${dryRun ? ' (dry run only)' : ''}`);
  const versions = await api(`/project/${SLUG}/version`);
  if (!Array.isArray(versions)) {
    throw new Error('Unexpected response from Modrinth when listing versions');
  }
  const sorted = [...versions].sort((a, b) => {
    const va = parseVersion(a.version_number) ?? [0, 0, 0];
    const vb = parseVersion(b.version_number) ?? [0, 0, 0];
    return compare(vb, va);
  });
  const targetEntry = versions.find((version) => String(version.version_number ?? '').trim().replace(/^v/i, '') === rawBefore);
  if (!targetEntry) {
    throw new Error(`Refusing to delete anything: target version ${rawBefore} is not on the Modrinth project.`);
  }
  console.log(`Target version present: ${describe(targetEntry)}`);
  const toDelete = [];
  for (const version of sorted) {
    const raw = String(version.version_number ?? '').trim().replace(/^v/i, '');
    const parsed = parseVersion(raw);
    let action;
    if (version.id === targetEntry.id || PROTECTED_IDS.has(version.id)) {
      action = 'KEEP (protected target version)';
    } else if (!parsed) {
      action = 'KEEP (non-numeric version, skipped)';
    } else if (compare(parsed, target) < 0) {
      action = 'DELETE (older)';
      toDelete.push(version);
    } else {
      action = 'KEEP (same numeric version or newer)';
    }
    console.log(`  ${describe(version)} => ${action}`);
  }
  console.log(`Found ${toDelete.length} version(s) to delete; ${versions.length - toDelete.length} version(s) to keep.`);

  if (dryRun) {
    console.log('Dry run only; nothing was deleted.');
    return;
  }
  if (toDelete.length === 0) {
    console.log('Nothing to delete.');
  }

  let failures = 0;
  for (const version of toDelete) {
    try {
      await api(`/version/${encodeURIComponent(version.id)}`, { method: 'DELETE' });
      console.log(`Deleted ${describe(version)}`);
    } catch (error) {
      failures++;
      console.error(`Could not delete ${describe(version)}: ${error.message}`);
      if (error.status === 401 || error.status === 403) {
        console.error('The Modrinth token lacks the VERSION_DELETE scope (Modrinth reports this as HTTP 401). Update the MODRINTH_TOKEN secret with VERSION_DELETE and run this workflow again.');
        break;
      }
    }
  }

  const remaining = await api(`/project/${SLUG}/version`);
  console.log(`Remaining versions (${remaining.length}):`);
  let olderLeft = 0;
  for (const version of remaining) {
    console.log(`  ${describe(version)}`);
    const parsed = parseVersion(version.version_number);
    if (parsed && compare(parsed, target) < 0) {
      olderLeft++;
    }
  }
  if (failures > 0 || olderLeft > 0) {
    throw new Error(`${failures} deletion(s) failed; ${olderLeft} version(s) older than ${rawBefore} remain.`);
  }
  console.log(`Done. No versions older than ${rawBefore} remain.`);
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
