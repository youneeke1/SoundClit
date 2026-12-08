// Builds the presence catalog from lines "abi|size|sha256|name size sha256;...".
const path = process.argv[2]
if (!path) throw new Error("usage: bun tools/presence-catalog.ts <entries.txt>")
const text = await Bun.file(path).text()
const abis: Record<string, unknown> = {}
for (const line of text.split("\n")) {
  if (!line.trim()) continue
  const [abi, size, sha256, files] = line.split("|")
  const map: Record<string, { size: number; sha256: string }> = {}
  for (const item of files.split(";")) {
    if (!item.trim()) continue
    const [name, len, digest] = item.trim().split(" ")
    map[name] = { size: Number(len), sha256: digest }
  }
  abis[abi] = { offset: 0, size: Number(size), sha256, files: map }
}
const total = Object.values(abis).reduce((sum, a) => sum + (a as { size: number }).size, 0)
process.stdout.write(JSON.stringify({ size: total, sha256: "0".repeat(64), abis }, null, 2) + "\n")
