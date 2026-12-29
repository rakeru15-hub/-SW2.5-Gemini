package com.example.sw25floating.data

import org.json.JSONObject

data class StatModifier(
    val name: String,
    val target: String, // "k" | "crit" | "db" | "hit" | "eva" | "def" | "vit_res" | "mnd_res"
    val delta: Int,
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("target", target)
        put("delta", delta)
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(obj: JSONObject): StatModifier = StatModifier(
            name = obj.optString("name", "補正"),
            target = obj.optString("target", "db"),
            delta = obj.optInt("delta", 0),
            enabled = obj.optBoolean("enabled", true)
        )
    }
}

data class DataPackInfo(
    val packId: String,
    val name: String,
    val version: String,
    val sourceBook: String,
    val isMaster: Boolean
)

data class MasterRace(
    val id: String,
    val name: String,
    val taint: Int,
    val baseTec: Int,
    val basePhy: Int,
    val baseSpi: Int,
    val diceA: String,
    val diceB: String,
    val diceC: String,
    val diceD: String,
    val diceE: String,
    val diceF: String,
    val languagesJson: String,
    val featuresJson: String,
    val unselectableSkillsJson: String = "[]"
) {
    fun diceList(): List<String> = listOf(diceA, diceB, diceC, diceD, diceE, diceF)
    override fun toString(): String = name
}

data class MasterSkill(
    val id: String,
    val name: String,
    val category: String,
    val expTable: String,
    val yutoKey: String
) {
    override fun toString(): String = name
}

data class MasterWeapon(
    val id: String,
    val name: String,
    val categoryEn: String,
    val categoryJa: String,
    val rank: String,
    val usage: String,
    val reqStr: Int,
    val hit: Int,
    val k: Int,
    val c: Int,
    val db: Int,
    val price: Int?
) {
    val displayCategory: String get() = categoryJa.ifBlank { categoryEn }
    override fun toString(): String = "$name ($usage) [$displayCategory/$rank] k$k @$c"
}

data class MasterArmor(
    val id: String,
    val name: String,
    val categoryEn: String,
    val categoryJa: String,
    val rank: String,
    val reqStr: Int,
    val eva: Int,
    val def: Int,
    val price: Int?
) {
    val displayCategory: String get() = categoryJa.ifBlank { categoryEn }
    override fun toString(): String = "$name [$displayCategory/$rank] 必筋$reqStr 防$def 回$eva"
}

data class MasterAccessory(
    val id: String,
    val name: String,
    val slotPart: String,
    val price: Int?,
    val isMagical: Boolean,
    val description: String
) {
    override fun toString(): String {
        val partStr = if (slotPart.isBlank()) "装飾品" else slotPart
        val priceStr = price?.let { "${it}G" } ?: "-"
        return "$name [$partStr / $priceStr]"
    }
}

data class MasterMagic(
    val id: String,
    val name: String,
    val skillCategory: String,
    val level: Int,
    val mpCost: Int?,
    val k: Int?,
    val c: Int?,
    val rangeShape: String,
    val target: String,
    val resistance: String,
    val summary: String
) {
    override fun toString(): String = "$name ($skillCategory Lv.$level)"
}

data class MasterFeat(
    val id: String,
    val name: String,
    val featType: String,
    val risk: String,
    val description: String,
    val modifiersJson: String,
    val prerequisitesJson: String = "[]"
) {
    override fun toString(): String = "$name - $description"
}

data class MasterArt(
    val id: String,
    val name: String,
    val artType: String,
    val level: Int,
    val summary: String,
    val modifiersJson: String
) {
    override fun toString(): String = "[$artType Lv.$level] $name - $summary"
}

data class MasterMonsterPart(
    val name: String,
    val partCount: Int,
    val attack: String,
    val hitBase: Int?,
    val hitFixed: Int?,
    val dmg: String?,
    val evaBase: Int?,
    val evaFixed: Int?,
    val def: Int,
    val hp: Int?,
    val mp: Int,
    val isCore: Boolean
)

data class MasterMonsterAbility(
    val partScope: String,
    val actionType: String,
    val name: String,
    val description: String
)

data class MasterMonsterSpoil(
    val rollRange: String,
    val itemText: String
)

data class MasterMonster(
    val id: String,
    val category: String,
    val level: Int,
    val name: String,
    val initiative: Int?,
    val notoriety: Int?,
    val weaknessVal: Int?,
    val weakness: String,
    val vitResBase: Int?,
    val mndResBase: Int?,
    val corePart: String,
    val extJson: String,
    val parts: List<MasterMonsterPart>,
    val abilities: List<MasterMonsterAbility> = emptyList(),
    val spoils: List<MasterMonsterSpoil> = emptyList()
) {
    override fun toString(): String = "Lv.$level $name [$category]"
}
