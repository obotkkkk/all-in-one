# Crack seed

Nether bedrock seed cracker (Minecraft 1.18+). Check your server's rules first.

- Addon: put the `jok-crack` jar into `mods/` (modules `bedrock-export`, `local-crack`).
- Version: the version the Nether was **generated** in, 1.18 or newer (`--mc 1.20.4 --server paper`). Older worlds are not supported.
- No seed on an old Paper world: add `--version paper`.
- PC: download `nbc-linux` or `nbc-windows.exe` from Releases, then `./nbc-linux bedrock.txt --threads 2 --version normal`
- Colab: open [crack.ipynb](https://colab.research.google.com/github/obotkkkk/all-in-one/blob/crack-seed/colab/crack.ipynb)
- `bedrock.txt` comes from the `bedrock-export` module or from `bot/bot.js`

Cracking library: [Nether_Bedrock_Cracker](https://github.com/19MisterX98/Nether_Bedrock_Cracker), LGPL-3.0.
