import { mkdir, writeFile } from 'node:fs/promises'
import { execFile } from 'node:child_process'
import { promisify } from 'node:util'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const exec = promisify(execFile)
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const outDir = path.join(root, 'src', 'api', 'generated')
const cli = path.join(root, 'node_modules', 'openapi-typescript', 'bin', 'cli.js')

function generate(specPath, target) {
  return exec(process.execPath, [cli, specPath, '-o', target], { cwd: root })
}

const services = [
  ['user', process.env.USER_OPENAPI ?? 'http://localhost:8081/v3/api-docs'],
  ['catalog', process.env.CATALOG_OPENAPI ?? 'http://localhost:8082/v3/api-docs'],
  ['booking', process.env.BOOKING_OPENAPI ?? 'http://localhost:8083/v3/api-docs'],
  ['payment', process.env.PAYMENT_OPENAPI ?? 'http://localhost:8084/v3/api-docs'],
]

await mkdir(outDir, { recursive: true })

for (const [name, url] of services) {
  const target = path.join(outDir, `${name}.ts`)
  try {
    const response = await fetch(url)
    if (!response.ok) {
      throw new Error(`${url} returned ${response.status}. Start that service with the local profile.`)
    }
    const spec = await response.text()
    const specPath = path.join(root, 'openapi', `${name}.live.json`)
    await writeFile(specPath, spec)
    await generate(specPath, target)
    console.log(`wrote ${name} from ${url}`)
  } catch (error) {
    const fallback = path.join(root, 'openapi', `${name}.json`)
    console.warn(`${name}: live spec unavailable (${error instanceof Error ? error.message : error})`)
    console.warn(`using ${fallback}`)
    await generate(fallback, target)
  }
}
