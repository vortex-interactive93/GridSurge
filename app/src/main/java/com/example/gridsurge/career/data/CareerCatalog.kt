package com.example.gridsurge.career.data

import com.example.gridsurge.career.model.CareerDirectiveTier
import com.example.gridsurge.career.model.DirectiveCategory
import com.example.gridsurge.career.model.TieredCareerDirective

object CareerCatalog {
    val DIRECTIVES = listOf(
        // COMBAT
        TieredCareerDirective(
            id = "car_sorties",
            title = "FIELD DEPLOYMENT",
            description = "Complete tactical arena deployments across any mode.",
            category = DirectiveCategory.COMBAT,
            currentProgress = 0,
            tiers = listOf(
                CareerDirectiveTier(1, 5, 100),
                CareerDirectiveTier(2, 25, 200),
                CareerDirectiveTier(3, 60, 350),
                CareerDirectiveTier(4, 100, 500)
            )
        ),
        TieredCareerDirective(
            id = "car_score",
            title = "VOLTAGE SURGE",
            description = "Achieve single-run score thresholds in high-intensity operations.",
            category = DirectiveCategory.COMBAT,
            currentProgress = 0,
            tiers = listOf(
                CareerDirectiveTier(1, 2500, 100),
                CareerDirectiveTier(2, 10000, 250),
                CareerDirectiveTier(3, 25000, 400),
                CareerDirectiveTier(4, 50000, 600)
            )
        ),
        TieredCareerDirective(
            id = "car_grid_clears",
            title = "GRID ERASER",
            description = "Perform total line decontamination clears across all arenas.",
            category = DirectiveCategory.COMBAT,
            currentProgress = 0,
            tiers = listOf(
                CareerDirectiveTier(1, 25, 100),
                CareerDirectiveTier(2, 100, 200),
                CareerDirectiveTier(3, 300, 350),
                CareerDirectiveTier(4, 750, 500)
            )
        ),

        // TACTICAL
        TieredCareerDirective(
            id = "car_combo",
            title = "COMBO CHAIN",
            description = "Sustain rapid energy cascades to build high overdrive multipliers.",
            category = DirectiveCategory.TACTICAL,
            currentProgress = 0,
            tiers = listOf(
                CareerDirectiveTier(1, 5, 100),
                CareerDirectiveTier(2, 10, 200),
                CareerDirectiveTier(3, 20, 350),
                CareerDirectiveTier(4, 35, 500)
            )
        ),
        TieredCareerDirective(
            id = "car_fever",
            title = "FEVER ARCHITECT",
            description = "Trigger Fever Surge overdrive activations under intense fire.",
            category = DirectiveCategory.TACTICAL,
            currentProgress = 0,
            tiers = listOf(
                CareerDirectiveTier(1, 5, 100),
                CareerDirectiveTier(2, 25, 200),
                CareerDirectiveTier(3, 75, 350),
                CareerDirectiveTier(4, 200, 500)
            )
        ),
        TieredCareerDirective(
            id = "car_blitz_runs",
            title = "BLITZ SPRINTER",
            description = "Complete high-velocity Time Blitz trial operations.",
            category = DirectiveCategory.TACTICAL,
            currentProgress = 0,
            tiers = listOf(
                CareerDirectiveTier(1, 3, 100),
                CareerDirectiveTier(2, 15, 200),
                CareerDirectiveTier(3, 40, 350),
                CareerDirectiveTier(4, 100, 500)
            )
        ),
        TieredCareerDirective(
            id = "car_glitch_runs",
            title = "DAILY OPERATIVE",
            description = "Complete daily anomaly seed simulations in Daily Glitch.",
            category = DirectiveCategory.TACTICAL,
            currentProgress = 0,
            tiers = listOf(
                CareerDirectiveTier(1, 1, 100),
                CareerDirectiveTier(2, 7, 200),
                CareerDirectiveTier(3, 14, 350),
                CareerDirectiveTier(4, 30, 500)
            )
        ),

        // MILESTONES
        TieredCareerDirective(
            id = "car_level",
            title = "OPERATIVE RANK",
            description = "Earn experience points to reach higher Operative Clearance Levels.",
            category = DirectiveCategory.MILESTONES,
            currentProgress = 0,
            tiers = listOf(
                CareerDirectiveTier(1, 5, 100),
                CareerDirectiveTier(2, 15, 200),
                CareerDirectiveTier(3, 30, 350),
                CareerDirectiveTier(4, 50, 500)
            )
        ),
        TieredCareerDirective(
            id = "car_clash_wins",
            title = "CLASH CONTENDER",
            description = "Conquer live rival gladiators in 1v1 Blitz Clash duels.",
            category = DirectiveCategory.MILESTONES,
            currentProgress = 0,
            tiers = listOf(
                CareerDirectiveTier(1, 1, 100),
                CareerDirectiveTier(2, 5, 200),
                CareerDirectiveTier(3, 15, 350),
                CareerDirectiveTier(4, 40, 500)
            )
        ),
        TieredCareerDirective(
            id = "car_titles",
            title = "PRESTIGE COLLECTOR",
            description = "Unlock prestigious callsign titles across ranked operations.",
            category = DirectiveCategory.MILESTONES,
            currentProgress = 0,
            tiers = listOf(
                CareerDirectiveTier(1, 2, 100),
                CareerDirectiveTier(2, 5, 200),
                CareerDirectiveTier(3, 10, 350),
                CareerDirectiveTier(4, 18, 500)
            )
        )
    )
}
