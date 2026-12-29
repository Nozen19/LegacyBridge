// Publishes the LegacyBridge project and the requested version to Modrinth.
// Runs in GitHub Actions with MODRINTH_TOKEN supplied from repository secrets.
import fs from 'node:fs';
import path from 'node:path';

const API = 'https://api.modrinth.com/v2';
const SLUG = 'legacybridge';
const USER_AGENT = 'Nozen19/LegacyBridge (https://github.com/Nozen19/LegacyBridge)';
const LOADERS = ['paper', 'purpur', 'spigot', 'bukkit'];
const GAME_VERSIONS = [
  '1.19', '1.19.1', '1.19.2', '1.19.3', '1.19.4',
  '1.20', '1.20.1', '1.20.2', '1.20.3', '1.20.4', '1.20.5', '1.20.6',
  '1.21', '1.21.1', '1.21.2', '1.21.3', '1.21.4', '1.21.5', '1.21.6', '1.21.7', '1.21.8', '1.21.9', '1.21.10', '1.21.11',
  '26.2', '26.3', '26.4', '26.4.1',
];
const CATEGORIES = ['utility', 'management'];
const ADDITIONAL_CATEGORIES = ['library'];
const PROJECT_DESCRIPTION = 'Bring Alpha 1.0.15-1.2.6, Beta 1.0-1.9, 1.0-1.6.4, old snapshots, 15w14a and April Fools 2.0 clients to your modern Spigot, Paper or Purpur 1.19+ server through ViaVersion. No proxy needed.';
const DESCRIPTION_LIMIT = 256;
const DEPENDENCIES = [
  { slug: 'viaversion', type: 'required' },
  { slug: 'viabackwards', type: 'required' },
  { slug: 'viarewind', type: 'required' },
  { slug: 'viaaprilfools', type: 'optional' },
];
const ICON_PATH = '.github/modrinth/icon.png';
const ICON_LIMIT = 256 * 1024;

let token = (process.env.MODRINTH_TOKEN ?? '').trim();
if ((token.startsWith('"') && token.endsWith('"')) || (token.startsWith("'") && token.endsWith("'"))) {
  token = token.slice(1, -1).trim();
}
token = token.replace(/^Bearer\s+/i, '').trim();

const dryRun = (process.env.DRY_RUN ?? '').toLowerCase() === 'true';
const createProject = (process.env.CREATE_PROJECT ?? 'true').toLowerCase() !== 'false';
const inputVersion = (process.env.VERSION_INPUT ?? '').trim().replace(/^v/i, '');
const gradle = fs.readFileSync('build.gradle', 'utf8');
const versionMatch = /version\s*=\s*['"]([^'"]+)['"]/.exec(gradle);
const version = inputVersion || (versionMatch ? versionMatch[1] : '');
if (!version) {
  throw new Error('Could not read the project version from build.gradle or VERSION_INPUT');
}
if (!dryRun && !token) {
  throw new Error('MODRINTH_TOKEN is missing. Add the repository secret MODRINTH_TOKEN with PROJECT_CREATE, PROJECT_READ, PROJECT_WRITE and VERSION_CREATE scopes.');
}

if (PROJECT_DESCRIPTION.length > DESCRIPTION_LIMIT) {
  throw new Error(`Modrinth project summary is ${PROJECT_DESCRIPTION.length} characters; the limit is ${DESCRIPTION_LIMIT}`);
}
const body = fs.readFileSync('MODRINTH.md', 'utf8');
const fullChangelog = fs.readFileSync('CHANGELOG.md', 'utf8');
function changelogFor(versionNumber, text) {
  const lines = text.split(/\r?\n/);
  const start = lines.findIndex((line) => new RegExp(`^##\\s+v?${versionNumber.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}(\\s|$)`).test(line));
  if (start < 0) {
    return text.trim();
  }
  let end = lines.length;
  for (let i = start + 1; i < lines.length; i++) {
    if (/^##\s/.test(lines[i])) {
      end = i;
      break;
    }
  }
  return lines.slice(start + 1, end).join('\n').trim();
}
const changelog = changelogFor(version, fullChangelog);
const legacyPath = path.join('build', 'libs', `LegacyBridge-${version}-legacy.jar`);
const paperPath = path.join('build', 'libs', `LegacyBridge-${version}-paper.jar`);
for (const file of [legacyPath, paperPath]) {
  if (!fs.existsSync(file)) {
    throw new Error(`Missing build output: ${file}`);
  }
}
const icon = fs.existsSync(ICON_PATH) ? fs.readFileSync(ICON_PATH) : null;
if (icon && icon.length > ICON_LIMIT) {
  throw new Error(`${ICON_PATH} is ${icon.length} bytes; the Modrinth icon limit is ${ICON_LIMIT} bytes`);
}

async function api(endpoint, init = {}) {
  const headers = { 'User-Agent': USER_AGENT, ...(init.headers ?? {}) };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  const response = await fetch(API + endpoint, { ...init, headers });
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
    const error = new Error(`Modrinth ${init.method ?? 'GET'} ${endpoint} failed with HTTP ${response.status}: ${text.slice(0, 600)}`);
    error.status = response.status;
    throw error;
  }
  return json;
}

async function resolveDependencies() {
  const resolved = [];
  for (const dependency of DEPENDENCIES) {
    const project = await api(`/project/${dependency.slug}`);
    resolved.push({ project_id: project.id, dependency_type: dependency.type });
  }
  return resolved;
}

const projectPayload = {
  slug: SLUG,
  title: 'LegacyBridge',
  description: PROJECT_DESCRIPTION,
  body,
  categories: CATEGORIES,
  additional_categories: ADDITIONAL_CATEGORIES,
  project_type: 'mod',
  client_side: 'unsupported',
  server_side: 'required',
  license_id: 'GPL-3.0-only',
  license_url: 'https://github.com/Nozen19/LegacyBridge/blob/main/LICENSE',
  source_url: 'https://github.com/Nozen19/LegacyBridge',
  issues_url: 'https://github.com/Nozen19/LegacyBridge/issues',
};

async function main() {
  if (dryRun) {
    console.log(`Dry run: version ${version}`);
    console.log(`Files: ${legacyPath} (${fs.statSync(legacyPath).size} bytes), ${paperPath} (${fs.statSync(paperPath).size} bytes)`);
    console.log(`Icon: ${icon ? `${icon.length} bytes` : 'none'}`);
    console.log(`Body: ${body.length} characters; changelog: ${changelog.length} characters`);
    let existing = null;
    try {
      existing = await api(`/project/${SLUG}`);
      console.log(`Project slug already exists: ${existing.id}`);
    } catch (error) {
      if (error.status !== 404) {
        throw error;
      }
      console.log(`Project slug "${SLUG}" is free`);
    }
    const dependencies = await resolveDependencies();
    console.log('Dependencies:', JSON.stringify(dependencies));
    console.log('Project payload:', JSON.stringify({ ...projectPayload, body: `<${body.length} chars>` }, null, 2));
    console.log('Dry run OK');
    return;
  }

  let project;
  try {
    project = await api(`/project/${SLUG}`);
    console.log(`Using existing Modrinth project ${project.id} (${project.slug})`);
    console.log('Existing project state:', JSON.stringify({
      title: project.title,
      status: project.status,
      requested_status: project.requested_status,
      moderator_message: project.moderator_message,
      published: project.published,
      updated: project.updated,
      versions: project.versions,
      icon_url: project.icon_url,
    }));
    try {
      const update = { ...projectPayload };
      delete update.slug;
      await api(`/project/${project.id}`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(update),
      });
      console.log(`Updated project description, body and links for ${project.id}`);
      const refreshed = await api(`/project/${project.id}`);
      console.log('Project state after update:', JSON.stringify({
        status: refreshed.status,
        requested_status: refreshed.requested_status,
        moderator_message: refreshed.moderator_message,
        published: refreshed.published,
        description: refreshed.description,
        body_length: typeof refreshed.body === 'string' ? refreshed.body.length : null,
        versions: refreshed.versions,
        icon_url: refreshed.icon_url,
      }));
    } catch (error) {
      console.warn(`Project metadata update failed (continuing with the existing page): ${error.message}`);
    }
  } catch (error) {
    if (error.status !== 404) {
      throw error;
    }
    if (!createProject) {
      throw new Error(`Project ${SLUG} does not exist and CREATE_PROJECT is false`);
    }
    console.log(`Creating Modrinth project "${SLUG}"`);
    const form = new FormData();
    form.append('data', JSON.stringify(projectPayload));
    project = await api('/project', { method: 'POST', body: form });
    console.log(`Created project ${project.id} (${project.slug}), status: ${project.status}`);
  }

  if (icon) {
    try {
      await api(`/project/${project.id}/icon?ext=png`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'image/png' },
        body: icon,
      });
      console.log('Uploaded project icon');
    } catch (error) {
      console.warn(`Icon upload failed (continuing without changing the icon): ${error.message}`);
    }
  }

  const existingVersions = await api(`/project/${project.id}/version`);
  const already = Array.isArray(existingVersions) ? existingVersions.find((entry) => entry.version_number === version) : null;
  if (already) {
    console.log(`Version ${version} already exists (${already.id}); nothing to upload.`);
    if (already.changelog === changelog) {
      console.log(`Changelog for version ${version} is already up to date.`);
    } else {
      try {
        await api(`/version/${already.id}`, {
          method: 'PATCH',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ changelog }),
        });
        console.log(`Updated changelog for existing version ${version} (${already.id})`);
      } catch (error) {
        console.warn(`Could not update changelog for existing version ${version}: ${error.message}`);
      }
    }
    console.log(`Version page: https://modrinth.com/plugin/${SLUG}/version/${version}`);
    return;
  }

  const dependencies = await resolveDependencies();
  const versionPayload = {
    name: version,
    version_number: version,
    changelog,
    dependencies,
    game_versions: GAME_VERSIONS,
    version_type: 'release',
    loaders: LOADERS,
    featured: false,
    status: 'listed',
    project_id: project.id,
    file_parts: ['legacy', 'paper'],
    primary_file: 'legacy',
    environment: 'server_only',
  };
  const form = new FormData();
  form.append('data', JSON.stringify(versionPayload));
  form.append('legacy', new Blob([fs.readFileSync(legacyPath)], { type: 'application/java-archive' }), path.basename(legacyPath));
  form.append('paper', new Blob([fs.readFileSync(paperPath)], { type: 'application/java-archive' }), path.basename(paperPath));
  console.log(`Uploading version ${version} with ${fs.statSync(legacyPath).size + fs.statSync(paperPath).size} bytes of files`);
  const created = await api('/version', { method: 'POST', body: form });
  console.log(`Published version ${created.version_number} (${created.id}), status: ${created.status}`);
  for (const file of created.files ?? []) {
    console.log(`File: ${file.filename} (${file.size} bytes) primary=${file.primary}`);
  }
  console.log(`Project page: https://modrinth.com/plugin/${SLUG}`);
  console.log(`Version page: https://modrinth.com/plugin/${SLUG}/version/${created.version_number}`);
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
