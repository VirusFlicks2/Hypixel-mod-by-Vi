# Code map

Where to look. Paths are under `src/main/java/vi/modid/`. Open the files named for your job, not the whole tree.

## How a feature is wired
- Settings and on/off: `<area>/<Name>Feature.java`, registered in `core/Features.java`.
- Behaviour (events, panels): usually `client/<Name>Client.java`, started from `client/SkyHubClient.java`.
- Pure logic with no game classes sits next to the feature, so it can be tested with plain Java.

## Shared helpers
| Need | Look in |
|---|---|
| Chat, tab list, sidebar, island | `skyblock/ChatFeed, TabList, Sidebar, SkyBlockLocation, Text` |
| Item prices | `skyblock/ItemPricer, LowestBinPrices`, `mining/BazaarPrices` |
| Item gains, sacks | `skyblock/ItemFeed`, `items/SackLogFeature` |
| Panels and Edit HUD | `hud/Panel, HudManager, HudWidget` |
| Menus (look) | `client/gui/Ui, Rounded, SkyHubScreen` |
| Session, daily, total, AFK, saving | `tracker/`, `lodestone/PeriodTracker`, `core/SafeFiles` |
| Per profile files | `core/Profiles` |
| World drawing | `render/WorldRender` |
| Spirit Leap and Party Finder menus drawn our way | `client/FancyMenu` (shared, size and clicks), `LeapMenu`, `PartyFinderMenu`, `mixin/FancyMenuMouseMixin` |
| Glow outlines | `mixin/MinecraftGlowMixin`, `EntityTeamColorMixin` |

## Areas
| Folder | What is in it |
|---|---|
| `mining/`, `crystalhollows/` | mining profit, glacite, forge timers; hollows map, routes, chests |
| `dungeons/`, `kuudra/` | map, splits, score, waypoints, best secret route (`SecretRoute` is plain Java, `client/SecretRouteClient` reads the game), Livid finder, blood camp timer, door highlight, chest value and profit; Kuudra run, profit, chests and fight helpers (`KuudraFight` reads the game, `*Logic` and `Pearl*` are plain Java) |
| `diana/` | burrows, mobs, loot, past events |
| `slayer/`, `combat/` | slayer timer, loot, highlights, Sven T5, boss helper, mini-bosses, RNG meter; deployables, cooldowns, quiver |
| `fishing/`, `foraging/`, `hunting/`, `chocolate/` | those skills, shards and the planner |
| `farming/`, `greenhouse/`, `minions/` | pests, visitors, contests, crop milestones and composter (`client/GardenClient` reads the game, `Crop`, `CropMilestones`, `JacobContests` and `Composter` are plain Java); greenhouse planner; minion fuel and profit |
| `pets/`, `misc/`, `party/`, `rift/`, `cakes/`, `calendar/`, `stonks/` | pet display and wheel; buffs, rare drops and the compact tab list (`TabSections` is plain Java, `client/CompactTabClient` draws it); party glow; rift and Split or Steal; Stonks Auction reminder |
| `items/`, `itemsearch/`, `bazaar/` | price breakdown and tooltips, enchant colors; rarity background (`ItemRarity` is plain Java, `client/ItemRarityClient` draws); item search, shopping list; price alerts, alerts for your own orders (`BazaarOrders`) |
| `whatsnew/`, `compat/` | patch notes screen; other mod checks |

## Where to add notes after a change
`../gradle.properties` (version), `src/main/resources/assets/modbyvi/whats_new.json`, `TEST_CHECKLIST.md`, `README_SETUP.md`.
