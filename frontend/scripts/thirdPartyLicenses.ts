import { readFileSync, readdirSync } from 'node:fs'
import { join } from 'node:path'
import type { Plugin } from 'vite'

type Dependency = { name: string; version: string; identifier?: string; text?: string }
type Package = { version: string; license?: string; dev?: boolean }

const permitted = new Set(['MIT', 'ISC', 'Apache-2.0', 'BSD-2-Clause', 'BSD-3-Clause', '0BSD', 'MIT-0'])
const inventory = 'bundled-licenses.json'
function read(path: string) {
  const text = readFileSync(path, 'utf8').trim()
  if (!text) throw new Error(`Empty file: ${path}`)
  return text
}

function checkLockfile(packages: Record<string, Package>) {
  for (const [path, pkg] of Object.entries(packages)) {
    if (!path) continue
    const name = path.split('node_modules/').at(-1)!
    if (pkg.license && permitted.has(pkg.license)) continue
    if (pkg.dev && (
      pkg.license === 'BlueOak-1.0.0' ||
      (name === 'type-fest' && pkg.license === '(MIT OR CC0-1.0)') ||
      (name === 'caniuse-lite' && pkg.license === 'CC-BY-4.0') ||
      (/^lightningcss($|-)/.test(name) && pkg.license === 'MPL-2.0')
    )) continue
    throw new Error(`Review ${path}@${pkg.version} license (${pkg.license ?? 'missing'}). See docs/licenses.md`)
  }
}

function licenseTexts(entry: Dependency, packages: Record<string, Package>) {
  const { name, version, identifier, text } = entry
  const id = `${name}@${version}`
  if (!identifier || !permitted.has(identifier)) throw new Error(`Review ${id}: ${identifier}`)
  const dirs = Object.keys(packages).filter((dir) =>
    dir.endsWith(`node_modules/${name}`) && packages[dir].version === version,
  )
  if (!dirs.length) throw new Error(`Not in package-lock.json: ${id}`)

  const terms = new Set(text?.trim() ? [text] : [])
  const notices = new Set<string>()
  for (const dir of dirs) {
    for (const file of readdirSync(dir, { withFileTypes: true })) {
      if (!file.isFile()) continue
      if (/^(licen[sc]e|copying)($|[.-])/i.test(file.name)) terms.add(read(join(dir, file.name)))
      if (/^(notice|copyright)($|[.-])/i.test(file.name)) notices.add(read(join(dir, file.name)))
    }
  }
  if (!terms.size && id === 'is-node-process@1.2.0' && identifier === 'MIT') {
    terms.add(read('licenses/is-node-process-1.2.0.txt'))
  }
  if (!terms.size) throw new Error(`Missing license text: ${id}`)
  return [`${id} (${identifier})`, ...terms, ...notices]
}

export function thirdPartyLicenses(): Plugin {
  return {
    name: 'pabal:third-party-licenses',
    apply: 'build',
    config: () => ({ build: { license: { fileName: inventory } } }),
    generateBundle: {
      order: 'post',
      handler(_, bundle) {
        const asset = bundle[inventory]
        if (asset?.type !== 'asset' || typeof asset.source !== 'string') {
          throw new Error('Vite license inventory missing')
        }
        const entries: Dependency[] = JSON.parse(asset.source)
        if (!entries.length) throw new Error('Vite license inventory empty')
        const { packages }: { packages: Record<string, Package> } = JSON.parse(read('package-lock.json'))
        checkLockfile(packages)

        // Tailwind inlines CSS before Vite enumerates the JavaScript chunks.
        const cssImports = read('src/index.css').matchAll(/@import\s+['"]((?:@[\w.-]+\/)?[\w-][\w.-]*)(?=['"/])/g)
        for (const [, name] of cssImports) {
          const pkg = packages[`node_modules/${name}`]
          if (!pkg) throw new Error(`Unknown CSS dependency: ${name}`)
          if (!entries.some((entry) => entry.name === name && entry.version === pkg.version)) {
            entries.push({ name, version: pkg.version, identifier: pkg.license })
          }
        }

        const sections = [
          'Pabal Messenger (Apache-2.0)', read('../LICENSE'),
          read('licenses/copied-sources.txt'),
          'Unicode emoji and CLDR data used by emojibase-data', read('licenses/Unicode-3.0.txt'),
        ]
        for (const entry of entries) {
          sections.push(...licenseTexts(entry, packages))
          if (entry.name === 'tldts') {
            sections.push(`Public Suffix List data (MPL-2.0, https://mozilla.org/MPL/2.0/).
List: https://publicsuffix.org/list/public_suffix_list.dat
Generated trie source: https://registry.npmjs.org/tldts/-/tldts-${entry.version}.tgz (package/src/data/trie.ts)`)
          }
        }
        delete bundle[inventory]
        this.emitFile({ type: 'asset', fileName: 'THIRD-PARTY-NOTICES.txt', source: sections.join('\n\n') + '\n' })
      },
    },
  }
}
