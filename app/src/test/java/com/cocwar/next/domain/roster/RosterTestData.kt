package com.cocwar.next.domain.roster

import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember

/** 花名册领域测试的造数工具：只构造合法模型，不包含任何业务期望。 */
internal const val ROSTER_TEST_TIME: Long = 1_700_000_000_000L

internal fun testMember(memberId: Long, name: String = "成员$memberId"): Member = Member(
    id = memberId,
    key = "member-key-$memberId",
    canonicalName = name,
    createdAt = ROSTER_TEST_TIME,
)

internal fun testRosterMember(
    memberId: Long,
    name: String = "成员$memberId",
    role: Role = Role.MEMBER,
    sortOrder: Int = (memberId * 1024L).toInt(),
    joinedAt: Long? = null,
): RosterMember = RosterMember(
    member = testMember(memberId, name),
    entry = RosterEntry(
        memberId = memberId,
        role = role,
        joinedAt = joinedAt,
        sortOrder = sortOrder,
    ),
)

internal fun testEntry(name: String, role: Role = Role.MEMBER): RosterBatchEntry =
    RosterBatchEntry(name = name, role = role)

internal fun testParsed(
    entries: List<RosterBatchEntry> = emptyList(),
    warnings: List<String> = emptyList(),
    errors: List<String> = emptyList(),
): RosterBatchParseResult = RosterBatchParseResult(entries, warnings, errors)

internal fun testAddTargets(outcome: RosterAddOutcome): List<RosterAddTarget> =
    (outcome as RosterAddOutcome.Ready).plan.targets
