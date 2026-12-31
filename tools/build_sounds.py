"""Makes the sounds in app/src/main/res/raw.

Six cues come finished from design/icons-3d/sounds, which is not published. The other nine are made here with the same
instruments (soft marimba bars and felt piano), so the whole set sounds like one hand played it. Things that
belong together mirror each other: open rises and close falls through the same notes, and so do on and off.

    blender --background --python tools/build_sounds.py
"""

import importlib.util
import sys
import shutil
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parent.parent
KIT = ROOT / "design/icons-3d/src/build_ui_sounds.py"
OUT = ROOT / "app/src/main/res/raw"

sys.dont_write_bytecode = True  # leaves nothing behind in the design folder
spec = importlib.util.spec_from_file_location("kit", KIT)
kit = importlib.util.module_from_spec(spec)
spec.loader.exec_module(kit)

C5, D5, E5, G5, A5, B5 = 523.25, 587.33, 659.25, 783.99, 880.00, 987.77
C6, D6, E6 = 1046.50, 1174.66, 1318.51
G4 = 392.00


def bars(length, *notes):
    """notes: (start in seconds, pitch, how long it rings, brightness, loudness)"""
    mix = np.zeros(int(length * kit.SR))
    for start, pitch, ring, bright, gain in notes:
        kit._mix_at(mix, kit._marimba_note(pitch, length - start, ring, bright, 0.07), start, gain)
    return mix


def felt(length, *notes):
    mix = np.zeros(int(length * kit.SR))
    for start, pitch, ring, gain in notes:
        kit._mix_at(mix, kit._felt_piano_note(pitch, length - start, ring), start, gain)
    return mix


def knock(pitch):
    """Wood on wood: a short dull bar with its octave below, and a felt hammer for the body."""
    wood = bars(0.320, (0, pitch, 0.034, 0.16, 1.0), (0, pitch / 2, 0.050, 0.05, 0.9))
    return wood + felt(0.320, (0, pitch / 2, 0.070, 0.55))


# The level is what each may take beside the six, which all sit at -18 dBFS.
CUES = {
    # A wall: lower and duller than a move.
    "move_edge": (bars(0.070, (0, 330.0, 0.012, 0.10, 1.0)), -21),
    # A page comes up, and goes down again.
    "open": (bars(0.190, (0, C5, 0.030, 0.30, 0.7), (0.030, E5, 0.034, 0.34, 0.8), (0.060, B5, 0.046, 0.36, 0.9)), -19),
    "close": (bars(0.170, (0, B5, 0.022, 0.24, 0.7), (0.028, E5, 0.030, 0.22, 0.8), (0.056, C5, 0.038, 0.18, 0.9)), -20),
    # Sideways: two neighbours, one light touch each.
    "change_tab": (bars(0.110, (0, G5, 0.016, 0.28, 0.8), (0.024, A5, 0.028, 0.32, 1.0)), -19),
    "toggle_on": (bars(0.120, (0, E5, 0.016, 0.30, 0.8), (0.030, E6, 0.032, 0.40, 0.9)), -19),
    "toggle_off": (bars(0.120, (0, E6, 0.014, 0.26, 0.7), (0.030, E5, 0.030, 0.18, 0.95)), -20),
    # Something is lifted off the shelf, and set down.
    "edit_on": (bars(0.170, (0, D5, 0.022, 0.26, 0.8), (0.026, A5, 0.026, 0.32, 0.85), (0.052, D6, 0.040, 0.36, 0.9)), -19),
    "edit_off": (bars(0.150, (0, A5, 0.018, 0.22, 0.7), (0.034, D5, 0.036, 0.16, 1.0)), -20),
    # The opening: one knock for every letter, tuned higher each time by the app, and the bar that joins them.
    "knock": (knock(C5 / 2), -18),
    "click": (bars(0.900, (0, C6, 0.020, 0.5, 0.8), (0.012, G5, 0.050, 0.3, 0.6)) + felt(0.900, (0, C5 / 2, 0.260, 0.7), (0.006, G4, 0.260, 0.7), (0.012, C5, 0.260, 0.7), (0.018, E5, 0.240, 0.6), (0.024, B5, 0.200, 0.3)), -19),
    # Good news that can wait.
    "notify": (felt(0.460, (0, G5, 0.110, 0.75), (0.110, C6, 0.150, 0.85), (0.118, E6, 0.120, 0.30)), -19),
}

if __name__ == "__main__":
    for cue in ("move", "select", "back", "error", "launch", "swap_screens"):
        shutil.copyfile(ROOT / f"design/icons-3d/sounds/{cue}.wav", OUT / f"{cue}.wav")
    for name, (raw, level) in CUES.items():
        done = kit._finalize_wav(raw, hpf_120=name not in ("notify", "knock", "click"), target_rms_db=level)
        kit._write_wav16(OUT / f"{name}.wav", done)
        print(f"{name:12s} {len(done) * 1000 / kit.SR:5.0f} ms  peak {20 * np.log10(np.max(np.abs(done))):5.1f} dBFS")
