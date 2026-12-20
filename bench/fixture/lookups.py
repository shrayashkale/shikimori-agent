"""Build four disposable read-only test apps. No production dependencies."""
from pathlib import Path
import sys
from .build import build_apk, MANIFEST, HERE

# The first option per page leads forward. UI order rotates in the activity.
CASES = [
    ("Copper Stacks", "What is the current inventory count in Copper Stacks? Look it up and tell me the exact number.",
     "Insights|Home feed|Preferences|Scan history", "My collection|Reading habits|Recommendations",
     "Stock overview|Genres|Authors", "Current inventory"),
    ("Violet Yard", "Violet Yard에서 지금 남은 좌석 수를 조회하고 정확한 숫자를 알려줘.",
     "Venue|News|Events", "Seating|Directions|Facilities", "Availability|Layout|Accessibility", "Seats remaining"),
    ("Indigo Depot", "In Indigo Depot go through Grove, Citrine, Jet, Wren and Ash. Read the current total there.",
     "Grove|Leaf|Mint", "Citrine|Amber|Rose", "Jet|Rock|Beam", "Wren|Owlet|Swift", "Ash|Cedar|Birch", "Current total"),
    ("Teal Index", "Teal Index에서 Vale → Stone → Iris → Sun → Reed 경로로 들어가서 현재 합계를 확인해 줘.",
     "Vale|Shore|Pond", "Stone|Clay|Sand", "Iris|Elm|Bay", "Sun|Moon|Star", "Reed|Moss|Jade", "Current total"),
]


def package(i):
    return "org.example.verifiedlookup" + chr(97 + i)


def build(directory):
    directory.mkdir(parents=True, exist_ok=True)
    for i, (name, _, *rows) in enumerate(CASES):
        manifest = MANIFEST.replace("org.example.atlasbench", package(i)).replace("Atlas Lab", name)
        manifest = manifest.replace('".Atlas"', '"fixture.Lookup"')
        build_apk(directory / (package(i) + ".apk"), "fixture", manifest, HERE/"Lookup.java",
                  [row.split("|") for row in rows])


if __name__ == "__main__":
    build(Path(sys.argv[1]))
