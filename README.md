# NTM: Fit For Production

An add-on for [NTM Continuum](https://github.com/Warfactory-Official/NTM-Continuum). Its machines run better in a proper building and worse, or dangerously, in a bad one, and live power lines shock whoever touches them. Not affiliated with the Warfactory team.

It is for Minecraft 1.21.1 with NeoForge 21.1.248 or newer, NTM Continuum 1.0.9 and Golem Core 1.0.9, and has to be installed on the server and on every client. It works beside NTM: Space 1.0.6 and uses FTB Chunks claims where installed.

## Grades

- **Proper:** every check passes. Bonuses apply.
- **Fine:** the checks that matter for safety pass. NTM's own numbers.
- **Bad:** a safety check fails. Penalties apply, and some machines get an accident after a warning.

| Machine | Safety checks | Also needed for Proper |
|---|---|---|
| Firebox, Heating Oven, Oil Burner, Wood Burner, Diesel Generator | fresh air; chimney when indoors | walls and roof, no burnable blocks within 2, walkway |
| Boiler, Industrial Boiler | walls and roof, fresh air and chimney for the fires in the room | walkway |
| Steam Engine, turbines | walls and roof | walkway |
| Stirling Engine | none | walls and roof, walkway |
| Combustion Engine, Gas Turbine | walls and roof, fresh air, chimney, no burnable blocks within 2 | walkway |
| Assembly, chemical, PUREX, rock mill, precision assembler, supercomputer | walls and roof | no fire in the room, walkway |
| Fluid Tank with something flammable | 8 blocks from any fire, or a wall between | walkway |
| Oil Refinery | the same | open sky, walkway |
| ZIRNOX, PWR, RBMK fuel rods, Watz, Research Reactor | walls and roof, every side closed with blocks that stop radiation | walkway |
| Cooling towers | open sky | |

The Wood Burner has no smoke pipe in NTM, so it has no chimney check.

- **Walls and roof:** the room is closed. Doors count as closed even while open. Pipes and machines built into a wall are no hole. More than a quarter of grate is a cage, not a building.
- **Fresh air:** one grate, iron bars, fence or open trapdoor to the outdoors for each fire in the room. A shaft may lead there. Only checked in places with Earth's air.
- **Chimney:** the smoke pipes lead to a smokestack that ends above the roof with nothing over it.
- **Walkway:** 1 wide and 2 high along a long side; a quarter of it may be taken by pipes.
- **Containment:** NTM's own rule, so Concrete Bricks, Ducrete, Reinforced Glass and closed blast doors, not plain concrete.

## Numbers at 100%

| | Proper | Bad |
|---|---|---|
| Recipe machines | 15% faster, 10% less power | 25% slower, 25% more power |
| Fires and engines | 10% more | half when short of air, otherwise 15% less |
| Steam engines, Stirling, turbines | 10% more, and turbines 10% again within 48 blocks of a reactor in proper containment | 15% less |
| Cooling towers | NTM's numbers | 25% slower |

A reactor's own heat is never touched.

## Accidents

The clock runs only while the machine does and somebody of its owner's team is online. Yellow sparks come first, a siren and a message at half time, a countdown in the last minute. Fixing the building stops it.

- **Fumes:** a fire short of air makes people in the room sick for a minute (a gas mask helps), then smothers until the room has air.
- **Burst:** a boiler in a bad boiler house bursts the way NTM's boiler does. The Industrial Boiler has no burst state in NTM, so it loses its water, steam and heat instead.
- **Leak:** a tank or refinery near a burning fire tears open and burns. Foam or CO2 puts it out, a blowtorch repairs it.

The mod never starts a meltdown. A building that stood in order for 10 minutes gets 10 minutes for repairs before penalties return.

## Power lines

The wires NTM's Cable Drum strings between poles shock players while they carry power. A line is live when anything on its net has power to give, so a line at a charged battery counts even while nothing uses it. It makes no difference which tool strung the wire.

| Line | Shock | Reaches |
|---|---|---|
| One wire (connectors, wooden and steel poles) | 2 hearts | on touch |
| Three wires (medium poles) | 4 hearts | half a block |
| Four wires (large poles, substations) | 7 hearts | 1 block, but not through blocks |

- A shock comes at most once a second. It is NTM's own electric damage, so normal armor doesn't help, and a full suit of metal armor protects as it does from a Tesla coil.
- Sparks show on a live wire when somebody comes within 2.5 blocks.
- The Inspector's Clipboard, used on a pole, tells whether the line is live and whether its lowest wire hangs out of reach.
- Ordinary cables are insulated. Animals and monsters are left alone unless `shockMobs` is on.
- Power that comes only from another mod's generator, straight into the cable, doesn't make a line live.

## Settings

`config/fitforproduction-server.toml` on the server, or Mods > NTM: Fit For Production > Config in singleplayer.

- `/fitforproduction preset carrot|stick|both` (operators)
- `/fitforproduction report` lists the bad machines nearby
- The Inspector's Clipboard shows one machine's checks, outlines its room and points at the problem. Used in the air it gives the report.

`accidents.damage = "BUILDING"` lets accidents break weak blocks around the machine, and a reactor meltdown break its owner's own claim, which FTB Chunks normally prevents. Never another team's land.

Shocks belong to the `stick` and `both` presets. `powerLines.shockStrength` sets how hard they hit, and 0 turns them off.

Worlds and settings from Proper Factories 0.1.0, this mod's old name, carry over. Take the old jar out first.

## Building

Java 21 is needed. Gradle downloads NeoForge, and the NTM Continuum and Golem Core jars from their GitHub releases.

- `./gradlew build` makes the jar in `build/libs`.
- `./gradlew runClient` starts the game with the mod, and `./gradlew runClient -Pspace` adds NTM: Space.

The hooks into NTM are Mixins. If an NTM update moves that code, the game stops while loading and names this mod.
FTB Chunks is called through hand-written signatures in `src/stubs`, which are not in the jar.

## License

MIT, see `LICENSE`. NTM Continuum, Golem Core and NTM: Space are separate mods with their own licenses, and nothing of theirs is in this repository.
