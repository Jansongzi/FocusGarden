import AVFoundation
import Foundation

// Usage: render_bgm_stems <output_wav_path>
// Arrangement bars synced at 104 BPM (~2.3077s/bar) to narration_chixin.wav (107.58s / 108.30s video)

struct MidiEvent {
    let sampleFrame: Int64
    let isNoteOn: Bool
    let channelIndex: Int
    let note: UInt8
    let velocity: UInt8
}

let dlsPath = "/System/Library/Components/CoreAudio.component/Contents/Resources/gs_instruments.dls"
let sampleRate: Double = 48000.0
let bpm: Double = 104.0
let beatSec: Double = 60.0 / bpm          // ~0.576923s
let barSec: Double = beatSec * 4.0        // ~2.307692s
let totalBars = 48                        // ~110.77s (trimmed cleanly in Python to exact MP4 duration ~108.30s)

let TR_RHODES = 0
let TR_MARIMBA = 1
let TR_VIBES = 2
let TR_BASS = 3
let TR_PAD = 4

let CHORDS: [String: (bass: UInt8, rhodes: [UInt8], pad: [UInt8], top: [UInt8])] = [
    "Fmaj9":  (41, [53, 57, 60, 64, 67], [60, 64, 67, 69], [72, 76, 79, 81]),
    "G6":     (43, [55, 59, 62, 64],     [62, 64, 67, 71], [74, 76, 79, 83]),
    "Em7":    (40, [52, 55, 59, 62],     [59, 62, 64, 67], [71, 74, 76, 79]),
    "Am9":    (45, [57, 60, 64, 67, 71], [60, 64, 67, 71], [72, 76, 79, 84]),
    "Dm9":    (38, [50, 53, 57, 60, 64], [57, 60, 64, 69], [72, 74, 77, 81]),
    "G13":    (43, [53, 57, 59, 64],     [59, 62, 65, 69], [74, 76, 79, 81]),
    "Cmaj9":  (36, [52, 55, 59, 62, 67], [60, 64, 67, 71], [72, 74, 76, 79]),
    "C9sus4": (36, [55, 58, 62, 65],     [60, 65, 67, 70], [72, 74, 77, 81]),
    "Bbmaj7": (46, [53, 57, 60, 62],     [58, 62, 65, 69], [74, 77, 81, 84]),
    "Am7":    (45, [55, 60, 64, 67],     [60, 64, 67, 72], [72, 76, 79, 83]),
    "Gm9":    (43, [53, 57, 58, 62],     [58, 62, 65, 69], [74, 77, 79, 81]),
]

func barChord(_ bar: Int) -> String {
    // Bars 0..7 (0.0s - 18.46s): Opening + Pain Hook
    if bar <= 7 {
        let cycle = ["Fmaj9", "G6", "Em7", "Am9", "Dm9", "G13", "Em7", "G13"]
        return cycle[bar]
    }
    // Bars 8..25 (18.46s - 60.00s): Solution + Focus + Purpose + Early Wake
    if bar <= 25 {
        let cycle = ["Fmaj9", "G6", "Em7", "Am9", "Dm9", "G13", "Cmaj9", "C9sus4"]
        return cycle[(bar - 8) % cycle.count]
    }
    // Bars 26..28 (60.00s - 66.92s): Early Sleep Aurora Lullaby
    if bar <= 28 {
        return ["Bbmaj7", "Am7", "Gm9"][bar - 26]
    }
    // Bars 29..40 (66.92s - 94.62s): Area/Todos/Steps + Vault + Indulgent Double
    if bar <= 40 {
        let cycle = ["Fmaj9", "G6", "Em7", "Am9", "Dm9", "G13", "Cmaj9", "C9sus4"]
        return cycle[(bar - 29) % cycle.count]
    }
    // Bars 41..44 (94.62s - 103.85s): Lay-Flat Purple + Time Shop
    if bar <= 44 {
        return ["Bbmaj7", "Am7", "Gm9", "C9sus4"][bar - 41]
    }
    // Bars 45..47 (103.85s - 110.77s): Outro resolving cadence
    return ["Dm9", "G13", "Fmaj9"][min(2, bar - 45)]
}

func deterministicJitter(_ seed: Int) -> Double {
    let x = sin(Double(seed) * 12.9898 + 78.233) * 43758.5453
    return x - floor(x)
}

func main() throws {
    guard CommandLine.arguments.count >= 2 else {
        fputs("Usage: render_bgm_stems <output.wav>\n", stderr)
        exit(2)
    }
    let outURL = URL(fileURLWithPath: CommandLine.arguments[1])
    let dlsURL = URL(fileURLWithPath: dlsPath)

    let engine = AVAudioEngine()
    let format = AVAudioFormat(standardFormatWithSampleRate: sampleRate, channels: 2)!

    let configs: [(prog: UInt8, pan: Float, vol: Float)] = [
        (4,  -0.16, 0.74), // Rhodes EP
        (12,  0.26, 0.62), // Marimba
        (11, -0.24, 0.58), // Vibraphone
        (33,  0.00, 0.80), // Finger Bass
        (89,  0.08, 0.44), // Warm Pad
    ]

    var samplers: [AVAudioUnitSampler] = []
    for cfg in configs {
        let s = AVAudioUnitSampler()
        engine.attach(s)
        engine.connect(s, to: engine.mainMixerNode, format: format)
        try s.loadSoundBankInstrument(
            at: dlsURL,
            program: cfg.prog,
            bankMSB: UInt8(kAUSampler_DefaultMelodicBankMSB),
            bankLSB: UInt8(kAUSampler_DefaultBankLSB)
        )
        s.stereoPan = cfg.pan
        s.masterGain = cfg.vol > 0 ? 20.0 * log10f(cfg.vol) : -40.0
        samplers.append(s)
    }

    var events: [MidiEvent] = []
    var seedCounter = 1

    func addNote(track: Int, beatStart: Double, beatDur: Double, note: UInt8, vel: Int, humanMs: Double = 0.0) {
        seedCounter += 1
        let jit = (deterministicJitter(seedCounter) - 0.35) * (humanMs / 1000.0)
        let tOn = max(0.0, beatStart * beatSec + jit)
        let tOff = max(tOn + 0.04, (beatStart + beatDur) * beatSec + jit)
        let v = UInt8(max(18, min(115, vel + Int((deterministicJitter(seedCounter + 99) - 0.5) * 8))))
        events.append(MidiEvent(sampleFrame: Int64(tOn * sampleRate), isNoteOn: true, channelIndex: track, note: note, velocity: v))
        events.append(MidiEvent(sampleFrame: Int64(tOff * sampleRate), isNoteOn: false, channelIndex: track, note: note, velocity: 0))
    }

    func addRolledChord(track: Int, beatStart: Double, beatDur: Double, notes: [UInt8], vel: Int, rollMs: Double = 16.0) {
        for (idx, n) in notes.enumerated() {
            addNote(
                track: track,
                beatStart: beatStart + Double(idx) * (rollMs / 1000.0) / beatSec,
                beatDur: beatDur,
                note: n,
                vel: vel - idx * 2,
                humanMs: 6.0
            )
        }
    }

    for bar in 0..<totalBars {
        let b0 = Double(bar * 4)
        let cname = barChord(bar)
        let ch = CHORDS[cname]!

        let isIntroLight = bar <= 7
        let isSleep = (bar >= 26 && bar <= 28)
        let isLayFlatShop = (bar >= 41 && bar <= 44)
        let isOutro = (bar >= 45)

        // 1. Rhodes Electric Piano
        if isIntroLight {
            addRolledChord(track: TR_RHODES, beatStart: b0, beatDur: 1.45, notes: ch.rhodes, vel: 60, rollMs: 18)
            addRolledChord(track: TR_RHODES, beatStart: b0 + 2.5, beatDur: 1.15, notes: ch.rhodes, vel: 54, rollMs: 14)
        } else if isSleep || isLayFlatShop {
            addRolledChord(track: TR_RHODES, beatStart: b0, beatDur: 3.85, notes: ch.rhodes, vel: 52, rollMs: 28)
        } else if isOutro {
            if bar < totalBars - 1 {
                addRolledChord(track: TR_RHODES, beatStart: b0, beatDur: 3.8, notes: ch.rhodes, vel: 62, rollMs: 24)
            } else {
                addRolledChord(track: TR_RHODES, beatStart: b0, beatDur: 6.5, notes: ch.rhodes, vel: 66, rollMs: 32)
            }
        } else {
            addRolledChord(track: TR_RHODES, beatStart: b0, beatDur: 2.2, notes: ch.rhodes, vel: 68, rollMs: 20)
            addRolledChord(track: TR_RHODES, beatStart: b0 + 2.5, beatDur: 1.35, notes: ch.rhodes, vel: 56, rollMs: 16)
        }

        // 2. Cute Marimba Pluck
        if !isSleep && !isOutro {
            if isIntroLight {
                let patternOffsets = [0.0, 0.5, 1.0, 2.0, 2.5, 3.5]
                let pickIdx = [0, 2, 1, 3, 2, 1]
                for (k, off) in patternOffsets.enumerated() {
                    let note = ch.top[pickIdx[k] % ch.top.count]
                    addNote(track: TR_MARIMBA, beatStart: b0 + off, beatDur: 0.42, note: note, vel: (k % 2 == 0) ? 74 : 60, humanMs: 7.0)
                }
            } else if !isLayFlatShop {
                let grooveHits: [(Double, Int, Int)] = (bar % 2 == 0)
                    ? [(0.0, 1, 64), (1.5, 2, 56), (3.0, 3, 60)]
                    : [(0.5, 2, 60), (2.0, 1, 66), (3.5, 0, 52)]
                for (off, nIdx, vel) in grooveHits {
                    addNote(track: TR_MARIMBA, beatStart: b0 + off, beatDur: 0.48, note: ch.top[nIdx % ch.top.count], vel: vel, humanMs: 8.0)
                }
            }
        }

        // 3. Vibraphone Bell Sparkles
        if isSleep || isLayFlatShop {
            for (k, off) in [0.0, 1.0, 2.0, 3.0].enumerated() {
                addNote(track: TR_VIBES, beatStart: b0 + off, beatDur: 1.4, note: ch.top[k % ch.top.count], vel: 58, humanMs: 10.0)
            }
        } else if bar == 8 || bar == 15 || bar == 29 || bar == 37 {
            addNote(track: TR_VIBES, beatStart: b0 + 0.0, beatDur: 1.6, note: ch.top[3], vel: 60, humanMs: 8.0)
            addNote(track: TR_VIBES, beatStart: b0 + 2.0, beatDur: 1.4, note: ch.top[2], vel: 54, humanMs: 8.0)
        } else if isOutro {
            if bar < totalBars - 1 {
                addNote(track: TR_VIBES, beatStart: b0 + 0.0, beatDur: 1.5, note: ch.top[2], vel: 58, humanMs: 8.0)
                addNote(track: TR_VIBES, beatStart: b0 + 2.0, beatDur: 1.5, note: ch.top[3], vel: 60, humanMs: 8.0)
            } else {
                addNote(track: TR_VIBES, beatStart: b0 + 0.0, beatDur: 2.8, note: ch.top[0], vel: 60, humanMs: 6.0)
                addNote(track: TR_VIBES, beatStart: b0 + 0.5, beatDur: 2.8, note: ch.top[1], vel: 58, humanMs: 6.0)
                addNote(track: TR_VIBES, beatStart: b0 + 1.0, beatDur: 3.5, note: ch.top[3], vel: 64, humanMs: 6.0)
            }
        }

        // 4. Electric Finger Bass
        if !isIntroLight && !isSleep && !isLayFlatShop {
            if isOutro {
                addNote(track: TR_BASS, beatStart: b0, beatDur: bar == totalBars - 1 ? 5.0 : 3.6, note: ch.bass, vel: 64, humanMs: 8.0)
            } else {
                addNote(track: TR_BASS, beatStart: b0 + 0.0, beatDur: 1.35, note: ch.bass, vel: 74, humanMs: 7.0)
                addNote(track: TR_BASS, beatStart: b0 + 1.5, beatDur: 0.75, note: ch.bass + 7, vel: 60, humanMs: 7.0)
                addNote(track: TR_BASS, beatStart: b0 + 2.5, beatDur: 1.25, note: ch.bass, vel: 70, humanMs: 7.0)
            }
        }

        // 5. Warm Pad
        if isSleep || isLayFlatShop || isOutro || (bar >= 21 && bar <= 25) || (bar >= 36 && bar <= 40) {
            let pVel = (isSleep || isLayFlatShop) ? 56 : 42
            let pDur = (bar == totalBars - 1) ? 6.5 : 3.92
            for n in ch.pad {
                addNote(track: TR_PAD, beatStart: b0, beatDur: pDur, note: n, vel: pVel, humanMs: 12.0)
            }
        }
    }

    events.sort {
        if $0.sampleFrame != $1.sampleFrame { return $0.sampleFrame < $1.sampleFrame }
        return !$0.isNoteOn && $1.isNoteOn
    }

    let maxChunk: AVAudioFrameCount = 512
    try engine.enableManualRenderingMode(.offline, format: format, maximumFrameCount: maxChunk)
    try engine.start()

    let totalSeconds = Double(totalBars) * barSec + 1.5
    let totalFrames = Int64(totalSeconds * sampleRate)

    if FileManager.default.fileExists(atPath: outURL.path) {
        try FileManager.default.removeItem(at: outURL)
    }
    let outFile = try AVAudioFile(
        forWriting: outURL,
        settings: format.settings,
        commonFormat: format.commonFormat,
        interleaved: format.isInterleaved
    )

    let renderBuf = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: maxChunk)!
    var evIdx = 0
    var cursor: Int64 = 0

    while cursor < totalFrames {
        let framesLeft = Int64(totalFrames - cursor)
        let nFrames = AVAudioFrameCount(min(Int64(maxChunk), framesLeft))
        let chunkEnd = cursor + Int64(nFrames)

        while evIdx < events.count && events[evIdx].sampleFrame < chunkEnd {
            let ev = events[evIdx]
            let sampler = samplers[ev.channelIndex]
            if ev.isNoteOn {
                sampler.startNote(ev.note, withVelocity: ev.velocity, onChannel: 0)
            } else {
                sampler.stopNote(ev.note, onChannel: 0)
            }
            evIdx += 1
        }

        let status = try engine.renderOffline(nFrames, to: renderBuf)
        switch status {
        case .success:
            try outFile.write(from: renderBuf)
        case .insufficientDataFromInputNode, .cannotDoInCurrentContext:
            break
        case .error:
            throw NSError(domain: "render_bgm_stems", code: 1, userInfo: [NSLocalizedDescriptionKey: "AVAudioEngine offline render failed"])
        @unknown default:
            break
        }
        cursor = chunkEnd
    }

    engine.stop()
    print("Rendered V4 melodic BGM stems: \(outURL.path) (\(String(format: "%.2f", totalSeconds))s, \(events.count / 2) MIDI notes)")
}

do {
    try main()
} catch {
    fputs("Error: \(error)\n", stderr)
    exit(1)
}
