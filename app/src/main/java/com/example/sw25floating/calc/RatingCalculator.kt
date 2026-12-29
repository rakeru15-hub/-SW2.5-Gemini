package com.example.sw25floating.calc

import android.content.Context
import com.example.sw25floating.data.Sw25Database
import kotlin.random.Random

data class DiceRollStep(
    val index: Int,
    val die1: Int,
    val die2: Int,
    val damage: Int,
    val isCritical: Boolean
) {
    val sum: Int get() = die1 + die2
}

data class CalculationResult(
    val rating: Int,
    val criticalValue: Int,
    val damageBonus: Int,
    val steps: List<DiceRollStep>,
    val totalDamage: Int,
    val isFumble: Boolean = false,
    val capped: Boolean = false
) {
    fun formatOutput(): String {
        val sb = StringBuilder()
        sb.append("k【").append(rating).append("】@【").append(criticalValue)
            .append("】db【").append(damageBonus).append("】\n")
        for (step in steps) {
            sb.append(step.index).append("回目(")
                .append(step.die1).append(",").append(step.die2).append(")")
            if (step.index == 1 && isFumble) sb.append(" 1ゾロ!")
            sb.append("\n")
        }
        if (isFumble) {
            sb.append("ダメージは0（1ゾロ自動失敗・経験点+50）")
        } else {
            sb.append("ダメージは").append(totalDamage)
            if (capped) sb.append("（上限100回で停止）")
        }
        return sb.toString()
    }

    fun formatDetailLine(): String {
        if (isFumble) return "1回目(1,1) -> 0（追加ダメージ無効）"
        val parts = steps.map { it.damage.toString() }.toMutableList()
        parts.add("${damageBonus}(db)")
        return parts.joinToString(" + ") + " = $totalDamage"
    }
}

class RatingCalculator(context: Context) {
    private val table: Map<Int, IntArray> = Sw25Database.getInstance(context).loadRatingTable()

    fun lookupDamage(rating: Int, rollSum: Int): Int {
        val damages = table[rating]
            ?: throw IllegalArgumentException("威力は0〜100の間で入力してください")
        if (rollSum !in 2..12) {
            throw IllegalArgumentException("出目は2〜12である必要があります")
        }
        return damages[rollSum - 2]
    }

    fun calculate(
        rating: Int,
        criticalValue: Int,
        damageBonus: Int,
        random: Random = Random.Default
    ): CalculationResult {
        require(rating in 0..100) { "威力(k)は0〜100で入力してください" }
        require(criticalValue >= 3) { "クリティカル値(@)は3以上で入力してください" }

        val steps = mutableListOf<DiceRollStep>()
        var ratingDamageTotal = 0
        var count = 0
        var capped = false
        val maxRolls = 100

        while (true) {
            count++
            val d1 = random.nextInt(1, 7)
            val d2 = random.nextInt(1, 7)
            val sum = d1 + d2
            if (sum == 2) {
                steps.add(DiceRollStep(count, d1, d2, 0, false))
                if (count == 1) {
                    return CalculationResult(
                        rating = rating,
                        criticalValue = criticalValue,
                        damageBonus = damageBonus,
                        steps = steps,
                        totalDamage = 0,
                        isFumble = true,
                        capped = false
                    )
                }
                break
            }
            val dmg = lookupDamage(rating, sum)
            val isCrit = sum >= criticalValue
            steps.add(DiceRollStep(count, d1, d2, dmg, isCrit))
            ratingDamageTotal += dmg

            if (!isCrit) break
            if (count >= maxRolls) {
                capped = true
                break
            }
        }

        return CalculationResult(
            rating = rating,
            criticalValue = criticalValue,
            damageBonus = damageBonus,
            steps = steps,
            totalDamage = ratingDamageTotal + damageBonus,
            isFumble = false,
            capped = capped
        )
    }
}
