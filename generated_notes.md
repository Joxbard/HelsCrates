# Hels Crates

## What This Mod Does

Hels Crates adds customizable loot boxes (crates) to your Minecraft server! Each crate type has its own key and unique rewards. Place a crate, use the matching key, and get awesome loot! Features beautiful 3D crate models and golden key textures.

## Features

- Create unlimited crate types with JSON config files
- **Beautiful 3D Models** - Wooden crate with metal brackets and lock, golden ornate keys
- Preview GUI - See all possible rewards before opening (clean layout, press ESC or click Close to exit)
- Pokemon Rewards - Give Pixelmon Pokemon as prizes
- Admin Edit GUI - Edit crate configs in-game
- Weighted random rewards - rare items appear less often (preview shows actual drop chance %!)
- Multiple rewards per crate opening
- Custom keys for each crate type (with optional glow effect)
- Works with Pixelmon items (Master Ball, etc.)
- Hot reload configs without restarting server

## How to Use

### For Players
1. Find or receive a crate key (matches your crate type)
2. Place a crate block in the world
3. **Shift + Right-click** to preview possible rewards
4. Right-click the crate with the matching key to open
5. Watch the opening animation and collect your rewards!

### Commands
- `/crate list` or `/crates` - Show all available crate types
- `/crate preview <crate_type>` - Preview rewards from anywhere
- `/crate info <crate_type>` - Same as preview
- `/crate givekey <crate_type> [player] [amount]` - Give keys (ops only)
- `/crate givecrate <crate_type>` - Give yourself a crate (ops only)
- `/crate reload` - Reload all crate configs (ops only)

### For Server Admins
**Configuration:**
- Crate configs are in `config/helscrates/crates/` folder
- Each crate type is a separate JSON file (e.g., `common.json`)
- Edit the files to customize rewards, weights, and display names
- Use `/crate reload` to apply changes without restart

**Pokemon Rewards (Pixelmon Required):**
```json
{
  "type": "pokemon",
  "species": "Pikachu",
  "level": 5,
  "weight": 40,
  "data": { "shiny": true }
}
```

## Tips & Tricks

- The `/crate preview` command and shift-click preview both show actual drop chances as percentages (e.g., "15.5%")
- Higher "weight" numbers in configs mean more common rewards
- Add `"guaranteed": true` to rewards that should always drop (shows as 100%)
- Use `%player%` in commands to insert the player's name
- Create themed crates (starter, legendary, event) for different occasions
- Shift-click any crate to preview without using a key
- Pokemon rewards support shinies, custom levels, and abilities
- Crates and keys are properly named in-game (hover to see details)

## Known Limitations

- Requires a matching key for each crate type (no universal keys yet)
- Pokemon rewards require Pixelmon mod to be installed