const mineflayer = require('mineflayer')
const fs = require('fs')
const readline = require('readline')
const { Vec3 } = require('vec3')

const mc = require('minecraft-protocol')
const PASS = process.env.PASS || ''
const HOST = process.env.HOST, PORT = Number(process.env.PORT || 25565)
const VER = process.env.VER || '26.1'
const rawLog = console.log
console.log = (...a) => {
  let t = a.map(x => typeof x === 'string' ? x : require('util').inspect(x, { depth: 6, breakLength: 150 })).join(' ')
  if (PASS) t = t.split(PASS).join('***')
  rawLog(new Date().toISOString().slice(11, 23), t)
}
process.on('uncaughtException', e => { console.log('[error] uncaughtException', e.stack || e); process.exit(1) })
process.on('unhandledRejection', e => console.log('[error] unhandledRejection', (e && e.stack) || e))
process.on('exit', c => console.log('[bot] process exit, code', c))

console.log('[bot] node', process.version, '| mineflayer', require('mineflayer/package.json').version, '|', HOST + ':' + PORT, '| version', VER)
mc.ping({ host: HOST, port: PORT }, (e, r) => {
  if (e) return console.log('[ping] FAILED:', e.message)
  console.log('[ping] server:', r.version, '| players:', r.players && r.players.online)
})

const bot = mineflayer.createBot({
  host: HOST, port: PORT, username: process.env.NAME, auth: 'offline',
  version: VER === 'auto' ? false : VER, viewDistance: 'tiny', hideErrors: false
})

// Log packet NAMES only, so passwords are never written
let spawned = false, prev = '', repeat = 0
const trace = name => {
  if (spawned) return
  if (name === prev) { repeat++; return }
  if (repeat) console.log('   ... repeated', repeat, 'times')
  prev = name; repeat = 0
  console.log(name)
}
bot._client.on('connect', () => console.log('[net] TCP connected'))
bot._client.on('state', (n, o) => console.log('[net] state', o, '->', n))
bot._client.on('packet', (d, m) => trace(`[packet] <- ${m.state}.${m.name}`))
bot._client.on('disconnect', d => console.log('[net] server disconnect (login/config):', d))
bot._client.on('kick_disconnect', d => console.log('[net] server kick:', d))
bot.on('login', () => console.log('[bot] login OK'))
bot.once('spawn', () => { spawned = true })
bot.on('death', () => console.log('[bot] died'))
const watchdog = setTimeout(() => { if (!spawned) console.log('[bot] not spawned after 30 s, see the last packets above') }, 30000)
watchdog.unref()
let scanned = false, lastLogin = 0

const inNether = () => !!bot.game && String(bot.game.dimension).includes('nether')

function scan () {
  if (!inNether()) return console.log('[bot] Not in the Nether:', bot.game.dimension)
  const cx = Math.floor(bot.entity.position.x / 16), cz = Math.floor(bot.entity.position.z / 16)
  const out = []
  for (const [dx, dz] of [[0, 0], [1, 0], [0, 1], [-1, 0], [0, -1]]) {
    for (let x = (cx + dx) * 16; x < (cx + dx) * 16 + 16; x++) {
      for (let z = (cz + dz) * 16; z < (cz + dz) * 16 + 16; z++) {
        for (const y of [4, 123]) {
          const b = bot.blockAt(new Vec3(x, y, z))
          if (!b) return console.log('[bot] Chunks not loaded yet, type !scan later')
          if (b.name === 'bedrock') out.push(`${x} ${y} ${z} Bedrock`)
        }
      }
    }
  }
  if (out.length < 40) return console.log('[bot] Not enough bedrock:', out.length)
  fs.writeFileSync('bedrock.txt', out.join('\n') + '\n')
  scanned = true
  console.log('[bot] RAM used:', Math.round(process.memoryUsage().rss / 1048576), 'MB')
  console.log(`[bot] Saved ${out.length} blocks. Type !quit`)
}

bot.on('messagestr', msg => {
  console.log(msg)
  if (process.env.PASS && msg.includes('/login') && Date.now() - lastLogin > 15000) {
    lastLogin = Date.now()
    bot.chat('/login ' + process.env.PASS)
  }
})
bot.on('spawn', () => console.log('[bot] spawn, dimension =', bot.game.dimension))
bot.on('resourcePack', () => bot.acceptResourcePack())
bot.on('windowOpen', w => w.slots.slice(0, w.inventoryStart).forEach((it, i) => {
  if (it) console.log(`[menu] slot ${i}: ${it.customName ? JSON.stringify(it.customName) : it.name}`)
}))
bot.on('kicked', (r, loggedIn) => console.log('[bot] Kicked, logged in =', loggedIn, r))
bot.on('error', e => console.log('[bot] Error:', e.stack || e))
bot.on('end', reason => { console.log('[bot] disconnected, reason:', reason); setTimeout(() => process.exit(0), 500) })
setInterval(() => { if (!scanned && bot.entity && inNether()) scan() }, 8000)

readline.createInterface({ input: process.stdin }).on('line', async line => {
  const [cmd, arg] = line.trim().split(' ')
  try {
    if (cmd === '!scan') scan()
    else if (cmd === '!quit') bot.quit()
    else if (cmd === '!slot') bot.setQuickBarSlot(Number(arg))
    else if (cmd === '!use') bot.activateItem()
    else if (cmd === '!click') await bot.clickWindow(Number(arg), 0, 0)
    else if (cmd === '!turn') await bot.look(bot.entity.yaw + Number(arg) * Math.PI / 180, 0, true)
    else if (cmd === '!walk') {
      bot.setControlState('forward', true)
      setTimeout(() => bot.setControlState('forward', false), Number(arg || 1) * 1000)
    } else if (line.trim()) bot.chat(line)
  } catch (e) { console.log('[bot] Command error:', e.message) }
})
