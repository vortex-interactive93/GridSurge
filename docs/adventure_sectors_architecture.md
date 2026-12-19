# Adventure Mode Architecture & File Overview

This document describes how Adventure mode stores, registers and resolves sectors and stages in GridSurge.

Current content: **5 handcrafted sectors, 9 stages each (45 stages)**. Any stage after number 45 comes from the procedural generator.

## Directory Location

Adventure mode files live under:

```
app/src/main/java/com/example/gridsurge/features/adventure/
```

---

## Current Architecture

Adventure mode uses one central registry plus one isolated pack file per handcrafted sector.

### 1. Central Router

* **`data/AdventureSectorRegistry.kt`** — the only entry point for stage lookups.
  * It registers `Sector01Pack` … `Sector05Pack` in its `init` block.
  * It keeps packs in `Map<Int, SectorPack>`, keyed by `sectorId`.
  * `getAllSectors()` / `SECTORS` returns all registered packs, sorted by `sectorId`.
  * `getStage(StageId)` returns the handcrafted stage, or falls back to `ProceduralStageGenerator` when the sector is not registered.
  * `getStageByGlobalIndex(n)` maps a flat stage number (1…N) to `StageId(sectorId, stageIndex)` with 9 stages per sector.

### 2. Isolated Sector Packs

Each handcrafted sector is one self-contained file:

| File | Sector | Name | Stages |
| :--- | :--- | :--- | :--- |
| `data/sectors/Sector01Pack.kt` | 1 | CHRONO NEXUS | 1–9 |
| `data/sectors/Sector02Pack.kt` | 2 | SOLAR FOUNDRY | 10–18 |
| `data/sectors/Sector03Pack.kt` | 3 | CRIMSON BREACH | 19–27 |
| `data/sectors/Sector04Pack.kt` | 4 | TOXIC SURGE | 28–36 |
| `data/sectors/Sector05Pack.kt` | 5 | QUANTUM SINGULARITY | 37–45 |

Every pack extends `BaseSectorPack` (`domain/provider/SectorPack.kt`) and holds:

* a `SectorMetadata` (`domain/model/SectorMetadata.kt`): id, name, subtitle, visual theme key, `totalStages` (default 9), reward title, reward star grant, base difficulty;
* a list of 9 `StageDefinition` objects (`domain/model/StageDefinition.kt`): blueprint (core placement, directive, objective, hazards), star benchmarks and mastery feat.

`validateIntegrity()` runs on registration and fails fast if a pack breaks its own rules.

### 3. Procedural Fallback

* **`core/ProceduralStageGenerator.kt`** builds a deterministic stage from `sectorId` and `stageIndex` for any sector that has no pack. Seeded generation means a given stage number always produces the same board.

### 4. Data, Theme And Presentation Layer

| File | Responsibility |
| :--- | :--- |
| `data/AdventureCatalog.kt` | Turns registry data into UI models for the sector map. |
| `data/AdventureRepository.kt` | Repository access for adventure state. |
| `data/CampaignOpeningBoardRegistry.kt` | Opening board layouts for campaign starts. |
| `data/SectorThemeRegistry.kt` | Visual theme per sector. |
| `data/RelicCatalog.kt` | Relic CyberWare definitions. |
| `data/sectors/Sector0XPack.kt` | Handcrafted stage data (see table). |

There is no longer a `Sector01BlueprintRegistry`, `Sector02BlueprintRegistry`, `Sector02BenchmarkRegistry` or `Sector01BenchmarkRegistry`. Blueprints and benchmarks live inside each `Sector0XPack` file. There is no `AdventureLevel.kt`.

### 5. Runtime

| File | Responsibility |
| :--- | :--- |
| `core/AdventureBoardManager.kt` | Loads a stage or blueprint onto the board. |
| `core/AdventureGameController.kt` | Runs the adventure session. |
| `core/AdventureMatchTimer.kt` | Stage timer. |
| `engine/AdventurePieceSpawner.kt` | Tray generation for adventure stages. |
| `engine/AdventureProgressionEngine.kt` | Stage unlock and progression. |
| `engine/BossBattleEngine.kt` | Multi-phase boss fights. |
| `engine/RelicCyberWareManager.kt` | Relic abilities. |
| `engine/NeuralAugmentDraftManager.kt` | Augment drafts. |
| `engine/StarRatingEvaluator.kt` | 3-star scoring. |

---

## Adding A New Handcrafted Sector

1. Create `data/sectors/Sector06Pack.kt` with `object Sector06Pack : BaseSectorPack(metadata, stages)`.
   * `sectorId = 6`, `totalStages = 9`, stages 46–54.
2. Add `registerPack(Sector06Pack)` to the `init` block of `AdventureSectorRegistry`.
3. Add the theme to `SectorThemeRegistry` and any new relic to `RelicCatalog`.
4. Confirm the 9 stages use board coordinates inside the playable range and that `validateIntegrity()` passes at app start.

Sectors without a pack keep working through `ProceduralStageGenerator`. No router change is needed for them.

## Legacy Adapters

`AdventureSectorRegistry.getLevelBlueprint()` and `getBenchmark()` remain for older engine callers. They resolve to a `StageDefinition` first, then map it to the old shape. Prefer `getStage()` in new code.
