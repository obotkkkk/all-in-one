# Jok Tools

Meteor Client addon for Minecraft 26.2 with a Nether bedrock seed cracker.

| Folder | Contents |
|---|---|
| `src/` | The addon |
| `cracker/` | Command line cracker (Linux, Windows) |
| `colab/` | Google Colab notebooks |
| `bot/` | Optional mineflayer bot that collects bedrock |

Check your server's rules first. Many servers ban seed cracking and bots.

## Install (PC)

1. Install Fabric Loader and Meteor Client for 26.2.
2. From [Releases](../../releases), put the `jok-tools` jar into `mods/`.
3. For local cracking, put `nbc-linux` or `nbc-windows.exe` into `<game dir>/oesf/`.

## Use

1. Stand in the Nether and enable `bedrock-export`.
2. In chat, click **Open bedrock folder** or **Open Colab cracker**.
3. Crack it one of two ways:
   - **This PC:** enable `local-crack`. Disable it to stop.
   - **Colab:** open [crack.ipynb](https://colab.research.google.com/github/obotkkkk/all-in-one/blob/main/colab/crack.ipynb), run the cells and upload `bedrock.txt`.
4. Enter the seed in `seed-finder` to locate structures and biomes.

Without the game: `./nbc-linux bedrock.txt --threads 2 --version normal`

## Settings

| Setting | Meaning |
|---|---|
| `world-version` / `--version` | `normal` (vanilla, Spigot) or `paper`, 1.18+ only |
| `threads` / `--threads` | CPU threads used |
| RAM | The cracker needs only a few MB, so there is no RAM setting. For the game, set `-Xmx` in your launcher. For the bot, use `--max-old-space-size`. |

## Bot (optional, Node 22+)

```bash
cd bot && npm install
HOST=example.com PORT=25565 NAME=mybot PASS=secret node --max-old-space-size=768 bot.js
```

## Release a new version

```bash
git tag v1.3.0 && git push origin v1.3.0
```

## Credits

- [Nether_Bedrock_Cracker](https://github.com/19MisterX98/Nether_Bedrock_Cracker) by 19MisterX98, LGPL-3.0
- [one-eye-stronghold-finder](https://github.com/FanyaOff/one-eye-stronghold-finder), stronghold module
