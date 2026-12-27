use bedrock_cracker::raw_data::{block::Block, block_type::BlockType, modes::{BedrockGeneration, OutputMode}};
use bedrock_cracker::{search_bedrock_pattern, CrackProgress};
use std::{fs, io::Write, process::exit, sync::mpsc, time::Instant};

const USAGE: &str = "usage: nbc <bedrock.txt> [--threads N] [--mc 1.18..26.x] [--server vanilla|spigot|paper] [--version normal|paper] [--output world|structure] [--interval SECONDS]";

fn fail(msg: &str) -> ! {
    eprintln!("{msg}\n{USAGE}");
    exit(1)
}

/// Accepts 1.18+ and 26.x, returns (major, minor, patch)
fn parse_mc(v: &str) -> Option<(u32, u32, u32)> {
    let mut p = v.split('.').map(|n| n.parse::<u32>().ok());
    let v = (p.next()??, p.next()??, match p.next() { Some(n) => n?, None => 0 });
    if p.next().is_some() || v < (1, 18, 0) || (v.0 > 1 && v.0 < 26) { return None; }
    Some(v)
}

fn main() {
    let mut args = std::env::args().skip(1);
    let (mut file, mut gen, mut out) = (None, BedrockGeneration::Normal, OutputMode::WorldSeed);
    let mut threads = std::thread::available_parallelism().map(|n| n.get()).unwrap_or(2) as u64;
    let mut interval = 5u64;
    let (mut mc, mut server, mut forced) = (None, String::from("vanilla"), false);
    while let Some(a) = args.next() {
        if !a.starts_with("--") {
            file = Some(a);
            continue;
        }
        let v = args.next().unwrap_or_else(|| fail("missing value"));
        match a.as_str() {
            "--threads" => threads = v.parse().ok().filter(|n| *n > 0).unwrap_or_else(|| fail("bad thread count")),
            "--interval" => interval = v.parse().unwrap_or_else(|_| fail("bad interval")),
            "--mc" => mc = Some(parse_mc(&v).unwrap_or_else(|| fail("unsupported version: bedrock depends on the seed only in 1.18 and newer"))),
            "--server" => match v.as_str() {
                "vanilla" | "spigot" | "paper" => server = v,
                _ => fail("bad server type"),
            },
            "--version" => gen = match { forced = true; v.as_str() } {
                "normal" => BedrockGeneration::Normal,
                "paper" => BedrockGeneration::Paper1_18,
                _ => fail("bad version"),
            },
            "--output" => out = match v.as_str() {
                "world" => OutputMode::WorldSeed,
                "structure" => OutputMode::StructureSeed,
                _ => fail("bad output"),
            },
            _ => fail("unknown option"),
        }
    }
    // Paper builds before 1.19.2-213 generated Nether bedrock differently
    if !forced && server == "paper" && mc.is_some_and(|v| v <= (1, 19, 2)) {
        gen = BedrockGeneration::Paper1_18;
    }
    println!("bedrock mode: {gen}");
    let path = file.unwrap_or_else(|| fail("missing bedrock file"));
    let text = fs::read_to_string(&path).unwrap_or_else(|e| fail(&format!("cannot read {path}: {e}")));
    let blocks: Vec<Block> = text.lines().filter_map(|l| {
        let p: Vec<&str> = l.split_whitespace().collect();
        if p.len() < 4 || p[3] != "Bedrock" { return None; }
        Some(Block::new(p[0].parse().ok()?, p[1].parse().ok()?, p[2].parse().ok()?, BlockType::BEDROCK))
    }).collect();
    if blocks.len() < 30 { fail("not enough bedrock blocks"); }
    println!("{} blocks, {} threads", blocks.len(), threads);

    let (tx, rx) = mpsc::channel();
    search_bedrock_pattern(&blocks, threads, gen, out, tx);
    let (start, mut done, mut last, mut found) = (Instant::now(), 0u64, 0u64, 0);
    for msg in rx {
        match msg {
            CrackProgress::Seed(s) => { found += 1; println!("SEED: {}", s as i64); }
            CrackProgress::Progress(n) => {
                done += n;
                let secs = start.elapsed().as_secs();
                if secs >= last + interval {
                    last = secs;
                    let pct = done as f64 / (1u64 << 48) as f64 * 100.0;
                    println!("{:.1}% - {} min elapsed, about {:.0} min left", pct, secs / 60, secs as f64 * (100.0 - pct) / pct / 60.0);
                }
            }
        }
        std::io::stdout().flush().ok();
    }
    println!("Done: {} seed(s) in {} s", found, start.elapsed().as_secs());
}
