# GalahPanjang (Paper 1.20+ / 1.21+)

## Build
`mvn -B package` -> `target/GalahPanjang-1.0.0.jar`. Put the jar in the server's `plugins/` folder.
No Maven on your PC? Push this folder to GitHub: the Actions tab builds the jar and offers it as a download.

## Set up and play
1. Stand on open ground and run `/galah buildmap`. The court extends 44 blocks towards +X (east)
   and 28 towards +Z (south) from where you stand.
2. Players: `/galah join`, then pick a team with the compass or `/galah team biru|merah`.
3. Admin: `/galah start`. For testing with 2 players, set `match.min-team-size: 1`.

## Rules as implemented
- `match.rounds` sets the number of rounds (default 3). Blue and Red alternate; with 3 or more,
  the trailing team chooses or attacks in the last one (random if level).
- 3v3 guards lines 1, 2 and 4. 4v4 guards all four.
- Sapu Bersih (+2): every surviving attacker (at least 2) completes a trip since the last sweep.
- Overtime: one team attacks for 60 s. One round trip wins it; otherwise the defenders win.
- The court is 18 wide, so the 1-block spine sits half a block off true centre.

## Note
Player inventories are held in memory while joined. A clean stop restores them; a server crash will not.
