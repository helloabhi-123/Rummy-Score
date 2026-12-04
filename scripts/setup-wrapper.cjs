// Downloads the unmodified wrapper from the official Gradle repository.
const https = require('node:https');
const fs = require('node:fs');
const path = require('node:path');
const root = path.resolve(__dirname, '..');
async function download(url, destination) {
  const response = await new Promise((resolve, reject) => https.get(url, resolve).on('error', reject));
  if (response.statusCode !== 200) throw new Error(`Download failed: ${response.statusCode} ${url}`);
  const chunks = [];
  for await (const chunk of response) chunks.push(chunk);
  fs.mkdirSync(path.dirname(destination), { recursive: true });
  fs.writeFileSync(destination, Buffer.concat(chunks));
}
(async () => {
  for (const [source, target] of [['gradlew', 'gradlew'], ['gradlew.bat', 'gradlew.bat'], ['gradle/wrapper/gradle-wrapper.jar', 'gradle/wrapper/gradle-wrapper.jar']]) {
    await download(`https://raw.githubusercontent.com/gradle/gradle/v8.9.0/${source}`, path.join(root, target));
    console.log(`Downloaded ${target}`);
  }
})().catch(error => { console.error(error.message); process.exitCode = 1; });
