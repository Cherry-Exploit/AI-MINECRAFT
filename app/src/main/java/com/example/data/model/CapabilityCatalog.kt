package com.example.data.model

enum class CapabilityCategory(
    val id: String,
    val displayName: String,
    val targetCount: Int,
    val outputHint: String,
    val defaultEdition: String,
) {
    SURVIVAL("survival", "Survival Assistant", 100, "Step-by-step survival plan & coordinates", "Both"),
    CRAFTING("crafting", "Crafting Assistant", 100, "Recipe JSON & crafting grid layout", "Both"),
    BUILDING("building", "Building Generator", 100, "Layer blueprint, block palette & dimensions", "Both"),
    REDSTONE("redstone", "Redstone Engineer", 100, "Circuit diagram, tick timings & materials", "Both"),
    COMMAND("command", "Command Generator", 100, "Runnable command / .mcfunction script", "Both"),
    MOD_ADDON("mod_addon", "Mod & Addon Creator", 100, "Java/Fabric/Forge/NeoForge or Bedrock JSON", "Both"),
    TEXTURE_PACK("texture_pack", "Texture Pack Creator", 80, "Texture specs, atlas JSON & pixel guide", "Both"),
    WORLD_GEN("world_gen", "World Generator", 80, "Biome/dimension/structure JSON & seed tips", "Both"),
    MOB_BOSS("mob_boss", "Mob & Boss Creator", 60, "Entity JSON, AI goals, animations & loot", "Both"),
    ENCHANT_ITEM("enchant_item", "Enchantment & Item", 50, "NBT/Components, datapack & Bedrock item JSON", "Both"),
    SERVER("server", "Server Assistant", 50, "server.properties, plugin config & tuning", "Java"),
    EDUCATION("education", "Minecraft Education", 50, "Interactive lesson plan & code lab", "Both"),
    TROUBLESHOOTING("troubleshooting", "Troubleshooting", 30, "Root cause, diff fix & verification steps", "Both"),
}

data class AiCapability(
    val id: String,
    val category: CapabilityCategory,
    val title: String,
    val description: String,
    val edition: String,
    val targetOutput: String,
    val promptTemplate: String,
    val systemDirective: String,
)

object CapabilityCatalog {
    val allCapabilities: List<AiCapability> by lazy { buildAll1000Capabilities() }

    val totalCount: Int
        get() = allCapabilities.size

    fun byCategory(category: CapabilityCategory): List<AiCapability> =
        allCapabilities.filter { it.category == category }

    fun search(query: String, category: CapabilityCategory? = null, editionFilter: String = "ALL"): List<AiCapability> {
        val q = query.trim().lowercase()
        return allCapabilities.filter { cap ->
            val catOk = category == null || cap.category == category
            val edOk = editionFilter == "ALL" || cap.edition == "Both" || cap.edition.equals(editionFilter, ignoreCase = true)
            val qOk = q.isEmpty() ||
                cap.title.lowercase().contains(q) ||
                cap.description.lowercase().contains(q) ||
                cap.category.displayName.lowercase().contains(q) ||
                cap.targetOutput.lowercase().contains(q)
            catOk && edOk && qOk
        }
    }

    fun matchRelevant(userPrompt: String, maxResults: Int = 3): List<AiCapability> {
        val lower = userPrompt.lowercase()
        val tokens = lower.split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }.toSet()
        if (tokens.isEmpty()) return emptyList()
        return allCapabilities
            .mapNotNull { cap ->
                val haystack = "${cap.title} ${cap.description} ${cap.category.displayName} ${cap.targetOutput}".lowercase()
                val score = tokens.count { haystack.contains(it) }
                if (score > 0) cap to score else null
            }
            .sortedByDescending { it.second }
            .take(maxResults)
            .map { it.first }
    }

    private fun matrix(
        category: CapabilityCategory,
        subjects: List<String>,
        actions: List<String>,
        outputFormat: (String, String) -> String,
        descFormat: (String, String) -> String,
        promptFormat: (String, String) -> String,
        editionOf: (Int, Int) -> String = { _, _ -> "Both" },
    ): List<AiCapability> {
        val result = ArrayList<AiCapability>(subjects.size * actions.size)
        var idx = 1
        subjects.forEachIndexed { sIdx, subject ->
            actions.forEachIndexed { aIdx, action ->
                val id = "${category.id}_${idx.toString().padStart(3, '0')}"
                val ed = editionOf(sIdx, aIdx)
                val out = outputFormat(subject, action)
                val title = "$action: $subject"
                result.add(
                    AiCapability(
                        id = id,
                        category = category,
                        title = title,
                        description = descFormat(subject, action),
                        edition = ed,
                        targetOutput = out,
                        promptTemplate = promptFormat(subject, action),
                        systemDirective = "Active Capability [$id] ${category.displayName} — $title. " +
                            "Target Edition: $ed. Deliverable: $out. " +
                            "Provide accurate, version-aware Minecraft mechanics, copy-ready code/JSON/commands when relevant, and zero hallucinated syntax.",
                    )
                )
                idx++
            }
        }
        return result
    }

    private fun buildAll1000Capabilities(): List<AiCapability> {
        val list = ArrayList<AiCapability>(1000)

        // 1. Survival Assistant — 10 x 10 = 100
        list += matrix(
            CapabilityCategory.SURVIVAL,
            subjects = listOf(
                "Early-Game Starter", "Iron & Coal", "Diamond Mining", "Nether Fortress",
                "Bastion Remnant", "End City & Elytra", "Ocean Monument", "Ancient City",
                "Trial Chambers", "Village Trading Hall",
            ),
            actions = listOf(
                "Complete Guide", "Gear Loadout", "Safe Strategy", "Resource Checklist",
                "XP Optimization", "Risk Mitigation", "Speedrun Route", "Base Setup",
                "Loot Priority", "Emergency Escape Plan",
            ),
            outputFormat = { _, _ -> "Survival Guide" },
            descFormat = { s, a -> "$a tailored for $s progression across Overworld, Nether, and End." },
            promptFormat = { s, a -> "Buat $a untuk $s di Minecraft survival mode lengkap dengan koordinat Y optimal dan tips bertahan hidup." },
        )

        // 2. Crafting Assistant — 10 x 10 = 100
        list += matrix(
            CapabilityCategory.CRAFTING,
            subjects = listOf(
                "Custom Tools & Weapons", "Armor Sets", "Food & Potions", "Storage Blocks",
                "Redstone Components", "Transport & Rails", "Decor & Lighting", "Magic & Beacons",
                "Smelting & Blast Fuels", "Automatic Crafter Chains",
            ),
            actions = listOf(
                "3x3 Shaped Recipe", "Shapeless Recipe", "Material Calculator", "Smithing Upgrade",
                "Brewing Sequence", "Auto-Crafter Setup", "Cost Comparison", "Java Recipe JSON",
                "Bedrock Recipe JSON", "Bulk Batch Planner",
            ),
            outputFormat = { _, a -> if (a.contains("JSON")) "JSON Recipe" else "Crafting Spec" },
            descFormat = { s, a -> "Generate exact $a with quantities, substitutes, and valid syntax for $s." },
            promptFormat = { s, a -> "Buatkan $a untuk kategori $s lengkap dengan jumlah bahan total dan format JSON valid." },
            editionOf = { _, a -> if (a == 7) "Java" else if (a == 8) "Bedrock" else "Both" },
        )

        // 3. Building Generator — 10 x 10 = 100
        list += matrix(
            CapabilityCategory.BUILDING,
            subjects = listOf(
                "Medieval Castle", "Modern Villa", "Japanese Pagoda", "Cyberpunk Tower",
                "Underground Bunker", "Floating Sky Island", "Fantasy Wizard Tower", "Harbor & Docks",
                "Desert Oasis Market", "Mega Survival Base",
            ),
            actions = listOf(
                "Block Palette", "Layer-by-Layer Blueprint", "Interior Layout", "Exterior Facade",
                "Lighting Plan", "Roof Geometry", "Landscaping Guide", "Material Estimator",
                "Starter-to-Mega Expansion", "Structure Fill Commands",
            ),
            outputFormat = { _, a -> if (a.contains("Command")) "Commands" else "Build Blueprint" },
            descFormat = { s, a -> "Design a detailed $a for a $s build with cohesive gradients and dimensions." },
            promptFormat = { s, a -> "Rancang $a untuk bangunan $s di Minecraft lengkap dengan palet blok, ukuran X/Y/Z, dan langkah bangun." },
        )

        // 4. Redstone Engineer — 10 x 10 = 100
        list += matrix(
            CapabilityCategory.REDSTONE,
            subjects = listOf(
                "3x3 Piston Door", "Item Sorter", "Super Smelter", "XP Gold Farm",
                "Iron Golem Farm", "Creeper Gunpowder Farm", "Bamboo/Sugarcane Farm", "Shulker Loader",
                "Minecart Unloader", "Combo Lock Vault",
            ),
            actions = listOf(
                "Circuit Diagram", "Tick Timing Table", "Materials List", "Compact Footprint",
                "Chunk-Safe Alignment", "Lag Optimization", "Bedrock Conversion", "Java Quasi-Connectivity",
                "On/Off Toggle Switch", "Troubleshoot Jamming",
            ),
            outputFormat = { _, _ -> "Redstone Design" },
            descFormat = { s, a -> "Engineer a reliable $a for $s with exact repeater ticks and comparator strengths." },
            promptFormat = { s, a -> "Buat $a untuk mesin redstone $s termasuk daftar komponen, timing tick, dan tata letak blok." },
            editionOf = { _, a -> if (a == 6) "Bedrock" else if (a == 7) "Java" else "Both" },
        )

        // 5. Command Generator — 10 x 10 = 100
        list += matrix(
            CapabilityCategory.COMMAND,
            subjects = listOf(
                "Custom Weapons", "OP Armor Sets", "Boss Summons", "Arena Minigames",
                "Custom Villager Shops", "Particle Effects", "Title & Actionbar HUD", "Teleport & Waypoints",
                "Scoreboard Timers", "World Border Events",
            ),
            actions = listOf(
                "Give / Summon Command", "Execute Conditional", "Datapack mcfunction", "Bedrock Function",
                "Chain Command Block", "Data Components (1.21+)", "Legacy NBT (1.20.1)", "Area Selector Filter",
                "Cooldown Logic", "Multiplayer Safe Loop",
            ),
            outputFormat = { _, _ -> "mcfunction / Command" },
            descFormat = { s, a -> "Generate syntax-accurate $a targeting $s with selector safety." },
            promptFormat = { s, a -> "Buat command Minecraft $a untuk $s yang siap copy-paste beserta penjelasan argumennya." },
            editionOf = { _, a -> if (a == 3) "Bedrock" else if (a in listOf(2, 5, 6)) "Java" else "Both" },
        )

        // 6. Mod & Addon Creator — 10 x 10 = 100
        list += matrix(
            CapabilityCategory.MOD_ADDON,
            subjects = listOf(
                "Custom Block", "Custom Item", "Custom Weapon", "Custom Armor",
                "Custom Ore & Toolset", "Custom Food & Effect", "Custom Tile/Block Entity", "Custom GUI Screen",
                "Custom Fluid", "Custom Particle",
            ),
            actions = listOf(
                "Fabric Java Class", "Forge Java Class", "NeoForge Java Class", "Datapack Definition",
                "Spigot/Paper Plugin", "Bedrock Behavior JSON", "Bedrock Resource JSON", "Bedrock Script API",
                "Manifest & Metadata", "Gradle Build Integration",
            ),
            outputFormat = { _, a -> if (a.contains("Java") || a.contains("Plugin")) "Java Code" else if (a.contains("Script")) "JavaScript" else "JSON / TOML" },
            descFormat = { s, a -> "Generate production-ready $a boilerplate and registration logic for $s." },
            promptFormat = { s, a -> "Buat implementasi lengkap $a untuk $s termasuk registrasi ID namespace, file konfigurasi, dan cara build." },
            editionOf = { _, a -> if (a <= 4 || a == 9) "Java" else "Bedrock" },
        )

        // 7. Texture Pack Creator — 8 x 10 = 80
        list += matrix(
            CapabilityCategory.TEXTURE_PACK,
            subjects = listOf(
                "16x16 Vanilla+", "32x32 HD Stylized", "64x64 Realistic PBR", "Sword & Tool Overlay",
                "Custom Armor Layer", "Animated Lava/Water", "GUI & Hotbar Theme", "Font & Skybox Pack",
            ),
            actions = listOf(
                "Color Palette Hex", "Pixel Grid Spec", "Atlas / Terrain JSON", "MCMeta Animation",
                "Normal/Roughness PBR", "Blockstate Model JSON", "Transparency Mask", "Bedrock Flipbook JSON",
                "UV Mapping Plan", "Upscale Strategy",
            ),
            outputFormat = { _, _ -> "Texture Spec / JSON" },
            descFormat = { s, a -> "Create authentic $a guidelines and pack definitions for $s textures." },
            promptFormat = { s, a -> "Buat $a untuk texture pack $s lengkap dengan kode warna hex, struktur folder, dan JSON terkait." },
            editionOf = { _, a -> if (a == 7) "Bedrock" else if (a == 3 || a == 5) "Java" else "Both" },
        )

        // 8. World Generator — 8 x 10 = 80
        list += matrix(
            CapabilityCategory.WORLD_GEN,
            subjects = listOf(
                "Custom Biome", "Custom Dimension", "Floating Archipelago", "Volcanic Wasteland",
                "Crystal Cave System", "Ancient Ruin Structure", "Custom Village Type", "Skyblock Void World",
            ),
            actions = listOf(
                "Biome Climate JSON", "Noise Router Settings", "Surface Rules", "Ore Distribution",
                "Tree / Feature Placement", "Structure Pool Jigsaw", "Mob Spawn Table", "Fog & Sky Palette",
                "Bedrock Feature Rule", "Seed Selection Tips",
            ),
            outputFormat = { _, _ -> "WorldGen JSON" },
            descFormat = { s, a -> "Generate world generation $a schema for $s with safe height bounds." },
            promptFormat = { s, a -> "Buatkan konfigurasi $a untuk world generator $s di Minecraft beserta struktur datapack/addon-nya." },
            editionOf = { _, a -> if (a == 8) "Bedrock" else if (a <= 5) "Java" else "Both" },
        )

        // 9. Mob & Boss Creator — 6 x 10 = 60
        list += matrix(
            CapabilityCategory.MOB_BOSS,
            subjects = listOf(
                "Warden-Tier Boss", "Emerald Golem", "Shadow Assassin", "Sky Dragon Mount",
                "NPC Merchant", "Elemental Spirit",
            ),
            actions = listOf(
                "Entity Behavior JSON", "AI Goal Priority", "Attack Phase Script", "Boss Bar & Music",
                "Loot Table JSON", "Spawn Egg & Rules", "Animation Controller", "Blockbench Bone Rig",
                "Java Renderer Class", "Damage & Drop Balancing",
            ),
            outputFormat = { _, a -> if (a.contains("Java")) "Java Class" else "Entity JSON" },
            descFormat = { s, a -> "Design custom $a for the $s mob with balanced HP, armor, and phases." },
            promptFormat = { s, a -> "Buat $a untuk mob/boss kustom $s lengkap dengan atribut HP, damage, dan perilaku AI." },
            editionOf = { _, a -> if (a == 8) "Java" else if (a == 0 || a == 6) "Bedrock" else "Both" },
        )

        // 10. Enchantment & Item Creator — 5 x 10 = 50
        list += matrix(
            CapabilityCategory.ENCHANT_ITEM,
            subjects = listOf(
                "Combat Enchantment", "Mining Utility Enchant", "Curse Mechanic", "Relic Artifact",
                "Elemental Potion Item",
            ),
            actions = listOf(
                "1.21 Enchantment JSON", "Bedrock Item Component", "Anvil & Table Weights", "Attribute Modifiers",
                "Particle Trigger Logic", "Cooldown & Durability", "Tooltip Lore Styling", "Advancement Hook",
                "Balance Curve Table", "Compatibility Exclusion",
            ),
            outputFormat = { _, _ -> "Item / Enchant JSON" },
            descFormat = { s, a -> "Build balanced $a configuration for a custom $s." },
            promptFormat = { s, a -> "Rancang $a untuk item atau enchantment kustom kategori $s di Minecraft." },
            editionOf = { _, a -> if (a == 0) "Java" else if (a == 1) "Bedrock" else "Both" },
        )

        // 11. Server Assistant — 5 x 10 = 50
        list += matrix(
            CapabilityCategory.SERVER,
            subjects = listOf(
                "Paper/Purpur SMP", "Fabric Modded Server", "Velocity Proxy Network", "Bedrock Dedicated Server",
                "MiniGame Hub",
            ),
            actions = listOf(
                "JVM Startup Flags", "server.properties Tuning", "Anti-Lag Chunk Limits", "Permission LuckPerms",
                "Backup Cron Script", "Firewall & Port Hardening", "Spark Profiler Audit", "Plugin Conflict Matrix",
                "Whitelist & Anti-Grief", "TPS Recovery Checklist",
            ),
            outputFormat = { _, _ -> "Server Config" },
            descFormat = { s, a -> "Generate hardened $a recommendations for running a smooth $s." },
            promptFormat = { s, a -> "Buat konfigurasi dan panduan $a untuk server Minecraft $s agar TPS stabil 20." },
            editionOf = { s, _ -> if (s == 3) "Bedrock" else "Java" },
        )

        // 12. Minecraft Education — 5 x 10 = 50
        list += matrix(
            CapabilityCategory.EDUCATION,
            subjects = listOf(
                "Chemistry Lab", "Python Coding Agent", "Historical Architecture", "Eco & Renewable Energy",
                "Math Geometry Grid",
            ),
            actions = listOf(
                "Lesson Plan", "Student Challenge Prompt", "Agent Code Solution", "NPC Dialogue Script",
                "Assessment Rubric", "Classroom World Setup", "Collaborative Task", "Command Block Demo",
                "Visual Experiment Guide", "Safety & Reset Script",
            ),
            outputFormat = { _, _ -> "Lesson / Code" },
            descFormat = { s, a -> "Create an engaging Minecraft Education $a focused on $s." },
            promptFormat = { s, a -> "Susun materi Minecraft Education ($a) untuk topik $s yang interaktif bagi siswa." },
        )

        // 13. Troubleshooting — 3 x 10 = 30
        list += matrix(
            CapabilityCategory.TROUBLESHOOTING,
            subjects = listOf(
                "Java Crash / Exit Code", "Bedrock Addon Error", "World / Chunk Corruption",
            ),
            actions = listOf(
                "Stacktrace Diagnosis", "Missing Dependency Fix", "JSON Syntax Repair", "Manifest UUID Fix",
                "Mixins Conflict Resolution", "Shader Compile Error", "Out-of-Memory Fix", "Texture Purple/Black Fix",
                "Version Downgrade Repair", "Safe Backup & Restore",
            ),
            outputFormat = { _, _ -> "Repair Report" },
            descFormat = { s, a -> "Diagnose and repair $a issues affecting $s with step-by-step verification." },
            promptFormat = { s, a -> "Bantu lakukan $a untuk masalah $s di Minecraft lengkap dengan penyebab dan langkah perbaikannya." },
        )

        return list
    }
}
