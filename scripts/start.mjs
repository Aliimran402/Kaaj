import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import {
  createReadStream, createWriteStream, existsSync, mkdirSync, mkdtempSync, readdirSync, renameSync, rmSync,
} from 'node:fs';
import { delimiter, join } from 'node:path';
import { pipeline } from 'node:stream/promises';
import { fileURLToPath } from 'node:url';
import { composeCommand, findJdk, jdkHome, probe, run, startServices } from './jobs/services.mjs';

const tools = fileURLToPath(new URL('../target/tools/', import.meta.url));
const { platform, arch } = process;

async function download(url) {
  const response = await fetch(url, { signal: AbortSignal.timeout(600000) });
  if (!response.ok) throw new Error(`Could not download ${url} (HTTP ${response.status}).`);
  return response;
}

function localJdk(directory) {
  const home = platform === 'darwin' ? join(directory, 'Contents', 'Home') : directory;
  return jdkHome(join(home, 'bin', 'javac'));
}

async function installJdk(destination) {
  const os = { win32: 'windows', darwin: 'mac', linux: 'linux' }[platform];
  const cpu = arch === 'arm64' ? 'aarch64' : arch;
  if (!os) throw new Error('Install a JDK 25 for this system and set JAVA_HOME.');
  console.log(`Installing Temurin JDK 25 for ${os}/${cpu} in target/tools...`);
  const release = await download('https://api.adoptium.net/v3/assets/latest/25/hotspot' +
    `?architecture=${cpu}&image_type=jdk&os=${os}&vendor=eclipse`);
  const [asset] = await release.json();
  if (!asset) throw new Error('No matching Temurin download. Install a JDK 25 and set JAVA_HOME.');
  const { link, checksum } = asset.binary.package;
  mkdirSync(tools, { recursive: true });
  const staging = mkdtempSync(join(tools, 'java-'));
  try {
    const archive = join(staging, platform === 'win32' ? 'jdk.zip' : 'jdk.tar.gz');
    await pipeline((await download(link)).body, createWriteStream(archive));
    const hash = createHash('sha256');
    for await (const chunk of createReadStream(archive)) hash.update(chunk);
    if (hash.digest('hex') !== checksum) throw new Error('Invalid Temurin JDK checksum.');
    // Windows ships bsdtar, which can unpack the Temurin ZIP as well.
    const tar = platform === 'win32' ? join(process.env.SystemRoot, 'System32', 'tar.exe') : 'tar';
    execFileSync(tar, ['-xf', archive, '-C', staging], { windowsHide: true, stdio: 'inherit' });
    const unpacked = readdirSync(staging, { withFileTypes: true }).find(entry => entry.isDirectory());
    if (!unpacked) throw new Error('The JDK archive is empty.');
    const replacement = join(staging, unpacked.name);
    if (!localJdk(replacement)) throw new Error('The downloaded JDK failed its java and javac checks.');
    const previous = join(staging, 'previous');
    if (existsSync(destination)) renameSync(destination, previous);
    try {
      renameSync(replacement, destination);
    } catch (error) {
      if (existsSync(previous)) renameSync(previous, destination);
      throw error;
    }
  } finally {
    rmSync(staging, { recursive: true, force: true });
  }
}

async function ensureJava() {
  let home = findJdk();
  if (!home) {
    const destination = join(tools, `jdk-25-${platform}-${arch}`);
    home = localJdk(destination);
    if (!home) {
      if (existsSync(destination)) console.log('Repairing the damaged project JDK...');
      await installJdk(destination);
      home = localJdk(destination);
    }
    if (!home) throw new Error(`Cannot run the JDK in ${destination}. Set JAVA_HOME to a working JDK 25.`);
  }
  console.log(`Using JDK at ${home}`);
  return home;
}

function locateDesktop() {
  const directories = platform === 'win32' ? [
    process.env.LOCALAPPDATA && join(process.env.LOCALAPPDATA, 'Programs', 'DockerDesktop', 'resources', 'bin'),
    process.env.ProgramFiles && join(process.env.ProgramFiles, 'Docker', 'Docker', 'resources', 'bin'),
  ] : ['/Applications/Docker.app/Contents/Resources/bin'];
  const directory = directories.find(dir => dir && existsSync(join(dir, platform === 'win32' ? 'docker.exe' : 'docker')));
  if (directory) process.env.PATH = directory + delimiter + process.env.PATH;
}

function installLinuxDocker(needsEngine) {
  const elevate = process.getuid() === 0 ? '' : 'sudo ';
  if (probe('apt-get --version').status === 0) {
    run(elevate + 'apt-get update');
    const packages = needsEngine ? ['docker.io'] : [];
    if (probe('apt-cache show docker-compose-plugin').status === 0 && !needsEngine) {
      packages.push('docker-compose-plugin');
    } else if (probe('apt-cache show docker-compose-v2').status === 0) {
      packages.push('docker-compose-v2');
    } else {
      packages.push('docker-compose');
    }
    run(elevate + 'apt-get install -y --no-remove --reinstall ' + packages.join(' '));
  } else if (probe('dnf --version').status === 0) {
    const packages = needsEngine ? ['moby-engine', 'docker-compose'] : ['docker-compose'];
    for (const name of packages) {
      const action = probe('rpm -q ' + name).status === 0 ? 'reinstall' : 'install';
      run(`${elevate}dnf ${action} -y ${name}`);
    }
  } else {
    throw new Error('Install Docker Engine with Compose for this Linux distribution, then rerun sh start.sh.');
  }
}

function ensureDockerTools() {
  if (platform !== 'linux') locateDesktop();
  const needsEngine = probe('docker --version').status !== 0;
  if (!needsEngine && composeCommand()) return;
  if (platform === 'win32') {
    if (probe('winget --version').status !== 0) {
      throw new Error('Install Docker Desktop or Microsoft App Installer (WinGet), then rerun start.cmd.');
    }
    const dockerId = '--exact --id Docker.DockerDesktop --source winget';
    const installed = probe('winget list ' + dockerId, 30000).status === 0;
    run(`winget ${installed ? 'repair' : 'install'} ${dockerId}`);
    locateDesktop();
  } else if (platform === 'darwin') {
    if (probe('brew --version').status !== 0) {
      throw new Error('Install Homebrew or Docker Desktop for Mac, then rerun sh start.sh.');
    }
    run('brew install --cask docker-desktop');
    locateDesktop();
  } else if (platform === 'linux') {
    installLinuxDocker(needsEngine);
  } else {
    throw new Error('Install Docker with Compose for this platform.');
  }
  if (probe('docker --version').status !== 0 || !composeCommand()) {
    throw new Error('Docker or Compose still fails its version check. Finish Docker setup and restart the launcher.');
  }
  if (platform !== 'linux') {
    console.log('Complete any Docker first-run prompts. If a restart is required, run this launcher again afterwards.');
  }
}

try {
  console.log(`Using Node.js ${process.version} on ${platform}/${arch}`);
  const javaHome = await ensureJava();
  ensureDockerTools();
  await startServices({ allowSudo: true, javaHome });
} catch (error) {
  console.error('Kaaj startup failed:', error.message);
  process.exitCode = 1;
}
