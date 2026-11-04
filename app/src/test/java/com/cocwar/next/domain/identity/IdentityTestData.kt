package com.cocwar.next.domain.identity

import com.cocwar.next.domain.model.Member

/** 身份管理测试的造数工具：只构造合法领域对象，不含业务期望。 */
internal const val IDENTITY_TEST_TIME: Long = 1_700_000_000_000L

internal fun identityMember(
    memberId: Long,
    name: String = "成员$memberId",
): Member = Member(
    id = memberId,
    key = "member-key-$memberId",
    canonicalName = name,
    createdAt = IDENTITY_TEST_TIME,
)

internal fun renameImpact(
    member: Member,
    inRoster: Boolean = true,
    warRecordCount: Int = 0,
    pendingRecordCount: Int = 0,
): MemberOperationImpact = MemberOperationImpact(
    member = member,
    inRoster = inRoster,
    warRecordCount = warRecordCount,
    pendingRecordCount = pendingRecordCount,
)

internal fun mergeImpact(
    source: Member,
    target: Member,
    sourceInRoster: Boolean = false,
    targetInRoster: Boolean = false,
    sourceWarRecordCount: Int = 0,
    targetWarRecordCount: Int = 0,
    coOccurringEventNames: List<String> = emptyList(),
): MergeImpact = MergeImpact(
    source = source,
    target = target,
    sourceWarRecordCount = sourceWarRecordCount,
    targetWarRecordCount = targetWarRecordCount,
    sourceInRoster = sourceInRoster,
    targetInRoster = targetInRoster,
    coOccurringEventNames = coOccurringEventNames,
)

internal fun history(
    member: Member,
    eventIds: Set<String> = emptySet(),
): MemberEventHistory = MemberEventHistory(member = member, eventIds = eventIds)
