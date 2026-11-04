package com.cocwar.next.domain.identity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 全局合并校验（PRD FR-6.7）：缺失 / 同 id / 同场冲突 / 双方在册必须选择 / 单方在册。
 */
class MergeMemberValidatorTest {

    private val source = identityMember(1, "余味")
    private val target = identityMember(2, "余味1")

    private fun validate(
        source: com.cocwar.next.domain.model.Member? = this.source,
        target: com.cocwar.next.domain.model.Member? = this.target,
        impact: MergeImpact? = mergeImpact(this.source, this.target),
        keepRosterOf: KeepRoster? = null,
    ): MergeValidation = MergeMemberValidator.validate(source, target, impact, keepRosterOf)

    @Test
    fun `source缺失返回SourceNotFound`() {
        assertEquals(MergeValidation.SourceNotFound, validate(source = null))
    }

    @Test
    fun `target缺失返回TargetNotFound`() {
        assertEquals(MergeValidation.TargetNotFound, validate(target = null))
    }

    @Test
    fun `两者都缺失时先报SourceNotFound`() {
        assertEquals(MergeValidation.SourceNotFound, validate(source = null, target = null))
    }

    @Test
    fun `同一身份返回SameMember`() {
        assertEquals(MergeValidation.SameMember, validate(source = source, target = source, impact = null))
    }

    @Test
    fun `存在同场冲突时返回冲突场次名`() {
        val impact = mergeImpact(source, target, coOccurringEventNames = listOf("2026年9月第1场"))
        val outcome = validate(impact = impact) as MergeValidation.CoOccurred

        assertEquals(listOf("2026年9月第1场"), outcome.eventNames)
    }

    @Test
    fun `多场同场冲突全部列出`() {
        val names = listOf("2026年9月第1场", "2026年10月第3场")
        val impact = mergeImpact(source, target, coOccurringEventNames = names)

        assertEquals(MergeValidation.CoOccurred(names), validate(impact = impact))
    }

    @Test
    fun `同场冲突优先于在册选择要求`() {
        val impact = mergeImpact(
            source,
            target,
            sourceInRoster = true,
            targetInRoster = true,
            coOccurringEventNames = listOf("某场"),
        )

        assertEquals(MergeValidation.CoOccurred(listOf("某场")), validate(impact = impact, keepRosterOf = null))
    }

    @Test
    fun `双方都在册且未选择时要求选择`() {
        val impact = mergeImpact(source, target, sourceInRoster = true, targetInRoster = true)

        assertEquals(MergeValidation.RosterChoiceRequired, validate(impact = impact, keepRosterOf = null))
    }

    @Test
    fun `双方都在册时采用用户的保留选择`() {
        val impact = mergeImpact(source, target, sourceInRoster = true, targetInRoster = true)

        assertEquals(
            MergeValidation.Ready(impact, KeepRoster.TARGET),
            validate(impact = impact, keepRosterOf = KeepRoster.TARGET),
        )
        assertEquals(
            MergeValidation.Ready(impact, KeepRoster.SOURCE),
            validate(impact = impact, keepRosterOf = KeepRoster.SOURCE),
        )
    }

    @Test
    fun `只有source在册时固定保留source并忽略传入选择`() {
        val impact = mergeImpact(source, target, sourceInRoster = true, targetInRoster = false)

        assertEquals(
            MergeValidation.Ready(impact, KeepRoster.SOURCE),
            validate(impact = impact, keepRosterOf = KeepRoster.TARGET),
        )
    }

    @Test
    fun `只有target在册时固定保留target并忽略传入选择`() {
        val impact = mergeImpact(source, target, sourceInRoster = false, targetInRoster = true)

        assertEquals(
            MergeValidation.Ready(impact, KeepRoster.TARGET),
            validate(impact = impact, keepRosterOf = KeepRoster.SOURCE),
        )
    }

    @Test
    fun `双方都不在册时保留选择为null并忽略传入值`() {
        val impact = mergeImpact(source, target, sourceInRoster = false, targetInRoster = false)

        assertEquals(
            MergeValidation.Ready(impact, null),
            validate(impact = impact, keepRosterOf = KeepRoster.SOURCE),
        )
    }

    @Test
    fun `双方都不在册且未传选择也是Ready`() {
        assertEquals(
            MergeValidation.Ready(mergeImpact(source, target), null),
            validate(keepRosterOf = null),
        )
    }

    @Test
    fun `影响面source与入参一致但target不一致时按TargetNotFound处理`() {
        val otherTarget = identityMember(3, "王五")
        val impact = mergeImpact(source, otherTarget)

        assertEquals(MergeValidation.TargetNotFound, validate(impact = impact))
    }

    @Test
    fun `影响面source与入参不一致时按SourceNotFound处理`() {
        val otherSource = identityMember(3, "王五")
        val impact = mergeImpact(otherSource, target)

        assertEquals(MergeValidation.SourceNotFound, validate(impact = impact))
    }

    @Test
    fun `影响面缺失时按SourceNotFound处理`() {
        assertEquals(MergeValidation.SourceNotFound, validate(impact = null))
    }

    @Test
    fun `合法合并返回同一影响面对象`() {
        val impact = mergeImpact(source, target, sourceWarRecordCount = 4, targetWarRecordCount = 2)

        val outcome = validate(impact = impact) as MergeValidation.Ready

        assertSame(impact, outcome.impact)
        assertEquals(4, outcome.impact.sourceWarRecordCount)
        assertEquals(2, outcome.impact.targetWarRecordCount)
        assertEquals(null, outcome.keepRosterOf)
    }

    @Test
    fun `source与target缺失时不会去读取影响面`() {
        assertEquals(MergeValidation.SourceNotFound, validate(source = null, impact = null))
    }
}
