package com.example.coursesys.service.selection;

import com.example.coursesys.common.api.ErrorCode;
import com.example.coursesys.common.exception.BusinessException;
import com.example.coursesys.concurrency.PhaseGuard;
import com.example.coursesys.concurrency.TimeConflictChecker;
import com.example.coursesys.dto.response.SimulateBidsResponse;
import com.example.coursesys.entity.ClassMeeting;
import com.example.coursesys.entity.SelectionCampaign;
import com.example.coursesys.entity.SelectionRound;
import com.example.coursesys.enums.CampaignState;
import com.example.coursesys.enums.RoundState;
import com.example.coursesys.mapper.ClassMeetingMapper;
import com.example.coursesys.service.audit.AdminAuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 第 1/2 轮仿真选课实现：
 * <ul>
 *   <li>优先把大量学生志愿集中在「文化、审美与诠释」「伟大的智慧」「价值、社会与进步」「体育类」等热门通识课程上，形成明显超额竞争；</li>
 *   <li>同时分散投点到普通课程，严格遵守同课唯一、已选不重投、上课时间不冲突与意愿值上限约束；</li>
 *   <li>自动跳过演示学生 {@code 20230001} 及本轮已投点学生，方便人工登录体验意愿值加权抽签。</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class BidSimulationServiceImpl implements BidSimulationService {

    private static final String RESERVED_DEMO_STUDENT_NO = "20230001";
    private static final String PRIMARY_HOT_KZMC = "文化、审美与诠释";
    private static final Set<String> SECONDARY_HOT_KZMC = Set.of(
            "伟大的智慧", "价值、社会与进步", "体育类"
    );
    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private final SelectionStateService stateService;
    private final PhaseGuard phaseGuard;
    private final TimeConflictChecker timeConflictChecker;
    private final ClassMeetingMapper classMeetingMapper;
    private final AdminAuditService auditService;
    private final TransactionTemplate transactionTemplate;
    private final JdbcTemplate jdbcTemplate;

    @Override
    public SimulateBidsResponse simulateBids(int roundNo, int studentCount, long operatorId) {
        if (roundNo != 1 && roundNo != 2) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "仿真模拟仅支持第 1 轮或第 2 轮");
        }
        int targetStudents = Math.max(50, Math.min(studentCount, 1500));
        long startNanos = System.nanoTime();

        return phaseGuard.withWriteLock(() ->
                transactionTemplate.execute(status -> {
                    SelectionCampaign campaign = stateService.requireCurrentCampaign();
                    if (!CampaignState.RUNNING.name().equals(campaign.getState())
                            || campaign.getCurrentRound() == null
                            || campaign.getCurrentRound() != roundNo) {
                        throw new BusinessException(ErrorCode.ROUND_NOT_OPEN,
                                "当前活动未处于第 " + roundNo + " 轮进行中");
                    }
                    SelectionRound round = stateService.requireRound(campaign.getId(), roundNo);
                    if (round.getState() != RoundState.BIDDING) {
                        throw new BusinessException(ErrorCode.ROUND_NOT_OPEN,
                                "第 " + roundNo + " 轮当前不处于填报中（BIDDING）状态，无法仿真投点");
                    }

                    long roundId = round.getId();

                    // 1. 加载未投点且非演示保留账号（20230001）的学生账户
                    List<StudentAccountRow> eligibleStudents = jdbcTemplate.query(
                            """
                            SELECT a.student_id, a.total_points, a.used_points
                            FROM student_round_account a
                            JOIN student_profile sp ON sp.id = a.student_id
                            WHERE a.round_id = ?
                              AND a.used_points = 0
                              AND sp.student_no <> ?
                            """,
                            (rs, rowNum) -> new StudentAccountRow(
                                    rs.getLong("student_id"),
                                    rs.getInt("total_points")
                            ),
                            roundId, RESERVED_DEMO_STUDENT_NO
                    );
                    if (eligibleStudents.isEmpty()) {
                        throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                                "本轮没有可模拟的未投点学生（可能已模拟完毕）");
                    }
                    Collections.shuffle(eligibleStudents, ThreadLocalRandom.current());
                    List<StudentAccountRow> pickedStudents = eligibleStudents.subList(
                            0, Math.min(targetStudents, eligibleStudents.size()));

                    // 2. 加载所有教学班时间片（内存索引）
                    Map<Long, List<ClassMeeting>> meetingsByClass = new HashMap<>();
                    for (ClassMeeting m : classMeetingMapper.selectAll()) {
                        meetingsByClass.computeIfAbsent(m.getClassId(), k -> new ArrayList<>()).add(m);
                    }

                    // 3. 加载所有仍有余量的教学班并按热门/普通分层
                    List<CandidateClass> allAvailable = jdbcTemplate.query(
                            """
                            SELECT tc.id, tc.kch, tc.jxbmc, c.kcmc, COALESCE(c.kzmc, '') AS kzmc,
                                   tc.capacity,
                                   (tc.capacity - tc.enrolled_count - tc.pending_release_count) AS avail
                            FROM teaching_class tc
                            JOIN course c ON c.kch = tc.kch
                            WHERE tc.capacity > (tc.enrolled_count + tc.pending_release_count)
                            """,
                            (rs, rowNum) -> new CandidateClass(
                                    rs.getLong("id"),
                                    rs.getString("kch"),
                                    rs.getString("jxbmc"),
                                    rs.getString("kcmc"),
                                    rs.getString("kzmc"),
                                    rs.getInt("capacity"),
                                    rs.getInt("avail")
                            )
                    );
                    if (allAvailable.isEmpty()) {
                        throw new BusinessException(ErrorCode.ROUND_STATE_CONFLICT, "当前没有可选余量教学班");
                    }

                    List<CandidateClass> tier1Hot = new ArrayList<>();
                    List<CandidateClass> tier2Hot = new ArrayList<>();
                    List<CandidateClass> normalAll = new ArrayList<>();
                    for (CandidateClass cls : allAvailable) {
                        if (PRIMARY_HOT_KZMC.equals(cls.kzmc())) {
                            tier1Hot.add(cls);
                        } else if (SECONDARY_HOT_KZMC.contains(cls.kzmc())) {
                            tier2Hot.add(cls);
                        } else {
                            normalAll.add(cls);
                        }
                    }

                    ThreadLocalRandom rng = ThreadLocalRandom.current();
                    Collections.shuffle(tier1Hot, rng);
                    Collections.shuffle(tier2Hot, rng);
                    Collections.shuffle(normalAll, rng);

                    // 聚焦 12 个「文化、审美与诠释」+ 8 个其他热门通识/体育班，确保形成 3~6 倍超额竞争
                    List<CandidateClass> primaryHotPool = tier1Hot.subList(0, Math.min(12, tier1Hot.size()));
                    List<CandidateClass> secondaryHotPool = tier2Hot.subList(0, Math.min(8, tier2Hot.size()));
                    List<CandidateClass> hotPool = new ArrayList<>(primaryHotPool.size() + secondaryHotPool.size());
                    hotPool.addAll(primaryHotPool);
                    hotPool.addAll(secondaryHotPool);
                    List<CandidateClass> normalPool = normalAll.subList(0, Math.min(90, normalAll.size()));

                    // 4. 加载已确认选课（用于第 2 轮避开已中签课程与时间冲突）
                    Map<Long, Set<String>> confirmedCoursesByStudent = new HashMap<>();
                    Map<Long, List<ClassMeeting>> confirmedMeetingsByStudent = new HashMap<>();
                    jdbcTemplate.query(
                            """
                            SELECT student_id, class_id, course_code
                            FROM enrollment
                            WHERE status = 'CONFIRMED'
                            """,
                            rs -> {
                                long sid = rs.getLong("student_id");
                                long cid = rs.getLong("class_id");
                                String code = rs.getString("course_code");
                                confirmedCoursesByStudent.computeIfAbsent(sid, k -> new HashSet<>()).add(code);
                                List<ClassMeeting> ms = meetingsByClass.get(cid);
                                if (ms != null && !ms.isEmpty()) {
                                    confirmedMeetingsByStudent.computeIfAbsent(sid, k -> new ArrayList<>()).addAll(ms);
                                }
                            }
                    );

                    // 5. 为每个学生生成 2~4 条合规志愿
                    List<Object[]> bidInsertArgs = new ArrayList<>(pickedStudents.size() * 3);
                    List<Object[]> accountUpdateArgs = new ArrayList<>(pickedStudents.size());
                    int simulatedStudentCount = 0;

                    for (StudentAccountRow stu : pickedStudents) {
                        long studentId = stu.studentId();
                        int remainingPoints = stu.totalPoints();
                        if (remainingPoints < 10) {
                            continue;
                        }

                        Set<String> usedCourses = new HashSet<>(
                                confirmedCoursesByStudent.getOrDefault(studentId, Collections.emptySet()));
                        List<ClassMeeting> occupiedMeetings = new ArrayList<>(
                                confirmedMeetingsByStudent.getOrDefault(studentId, Collections.emptyList()));

                        int desiredHot = hotPool.isEmpty() ? 0 : (rng.nextInt(100) < 70 ? 2 : 1);
                        int desiredNormal = normalPool.isEmpty() ? 0 : (rng.nextInt(100) < 60 ? 2 : 1);

                        List<CandidateClass> chosenHot = new ArrayList<>();
                        List<CandidateClass> chosenNormal = new ArrayList<>();

                        for (int attempt = 0; attempt < 15 && chosenHot.size() < desiredHot; attempt++) {
                            CandidateClass cand = pickHotClass(primaryHotPool, secondaryHotPool, rng);
                            if (cand == null) {
                                break;
                            }
                            if (tryAccept(cand, usedCourses, occupiedMeetings, meetingsByClass)) {
                                chosenHot.add(cand);
                            }
                        }

                        for (int attempt = 0; attempt < 15 && chosenNormal.size() < desiredNormal; attempt++) {
                            CandidateClass cand = normalPool.get(rng.nextInt(normalPool.size()));
                            if (tryAccept(cand, usedCourses, occupiedMeetings, meetingsByClass)) {
                                chosenNormal.add(cand);
                            }
                        }

                        int totalChosen = chosenHot.size() + chosenNormal.size();
                        if (totalChosen == 0) {
                            continue;
                        }

                        // 分配意愿值：热门课给更高权重，同时保留不同学生的分层差距（高投/中投/低投）
                        int usedPoints = 0;
                        int slotsLeft = totalChosen;

                        for (CandidateClass cls : chosenHot) {
                            int maxAllowed = remainingPoints - usedPoints - (slotsLeft - 1);
                            if (maxAllowed < 1) {
                                break;
                            }
                            int pts;
                            int tierRoll = rng.nextInt(100);
                            if (tierRoll < 25) {
                                pts = rng.nextInt(45, 76); // 高意愿重仓
                            } else if (tierRoll < 75) {
                                pts = rng.nextInt(25, 46); // 中等意愿
                            } else {
                                pts = rng.nextInt(10, 26); // 试探性低投
                            }
                            pts = Math.max(1, Math.min(pts, maxAllowed));
                            bidInsertArgs.add(new Object[]{roundId, studentId, cls.id(), cls.courseCode(), pts});
                            usedPoints += pts;
                            slotsLeft--;
                        }

                        for (CandidateClass cls : chosenNormal) {
                            int maxAllowed = remainingPoints - usedPoints - (slotsLeft - 1);
                            if (maxAllowed < 1) {
                                break;
                            }
                            int pts = rng.nextInt(8, 28);
                            pts = Math.max(1, Math.min(pts, maxAllowed));
                            bidInsertArgs.add(new Object[]{roundId, studentId, cls.id(), cls.courseCode(), pts});
                            usedPoints += pts;
                            slotsLeft--;
                        }

                        if (usedPoints > 0) {
                            accountUpdateArgs.add(new Object[]{usedPoints, roundId, studentId});
                            simulatedStudentCount++;
                        }
                    }

                    // 6. 批量落库
                    if (!bidInsertArgs.isEmpty()) {
                        jdbcTemplate.batchUpdate(
                                """
                                INSERT INTO bid (round_id, student_id, class_id, course_code, points, status)
                                VALUES (?, ?, ?, ?, ?, 'ACTIVE')
                                """,
                                bidInsertArgs
                        );
                    }
                    if (!accountUpdateArgs.isEmpty()) {
                        jdbcTemplate.batchUpdate(
                                """
                                UPDATE student_round_account
                                SET used_points = used_points + ?
                                WHERE round_id = ? AND student_id = ?
                                """,
                                accountUpdateArgs
                        );
                    }

                    // 7. 统计当前轮次超额竞争教学班与 Top 8 热门班
                    Integer oversubscribed = jdbcTemplate.queryForObject(
                            """
                            SELECT COUNT(*) FROM (
                                SELECT b.class_id, COUNT(*) AS bid_cnt,
                                       (tc.capacity - tc.enrolled_count - tc.pending_release_count) AS avail
                                FROM bid b
                                JOIN teaching_class tc ON tc.id = b.class_id
                                WHERE b.round_id = ? AND b.status = 'ACTIVE'
                                GROUP BY b.class_id, tc.capacity, tc.enrolled_count, tc.pending_release_count
                                HAVING COUNT(*) > (tc.capacity - tc.enrolled_count - tc.pending_release_count)
                            ) t
                            """,
                            Integer.class,
                            roundId
                    );

                    List<SimulateBidsResponse.HotClassSummary> topHotClasses = jdbcTemplate.query(
                            """
                            SELECT tc.id AS class_id, tc.jxbmc, c.kcmc AS course_name,
                                   COALESCE(c.kzmc, '') AS kzmc,
                                   tc.capacity,
                                   (tc.capacity - tc.enrolled_count - tc.pending_release_count) AS avail,
                                   COUNT(b.id) AS bid_cnt
                            FROM bid b
                            JOIN teaching_class tc ON tc.id = b.class_id
                            JOIN course c ON c.kch = tc.kch
                            WHERE b.round_id = ? AND b.status = 'ACTIVE'
                            GROUP BY tc.id, tc.jxbmc, c.kcmc, c.kzmc, tc.capacity, tc.enrolled_count, tc.pending_release_count
                            ORDER BY bid_cnt DESC, tc.id ASC
                            LIMIT 8
                            """,
                            (rs, rowNum) -> new SimulateBidsResponse.HotClassSummary(
                                    rs.getLong("class_id"),
                                    rs.getString("jxbmc"),
                                    rs.getString("course_name"),
                                    rs.getString("kzmc"),
                                    rs.getInt("capacity"),
                                    rs.getInt("avail"),
                                    rs.getInt("bid_cnt")
                            ),
                            roundId
                    );

                    long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
                    SimulateBidsResponse response = new SimulateBidsResponse(
                            roundNo,
                            simulatedStudentCount,
                            bidInsertArgs.size(),
                            hotPool.size(),
                            oversubscribed == null ? 0 : oversubscribed,
                            durationMs,
                            topHotClasses
                    );

                    auditService.record(
                            operatorId,
                            "SIMULATE_BIDS",
                            "SELECTION_ROUND",
                            String.valueOf(roundNo),
                            toJson(Map.of(
                                    "roundNo", roundNo,
                                    "simulatedStudents", simulatedStudentCount,
                                    "bidsCreated", bidInsertArgs.size(),
                                    "hotClassCount", hotPool.size(),
                                    "oversubscribedClassCount", response.oversubscribedClassCount(),
                                    "durationMs", durationMs
                            ))
                    );

                    return response;
                }));
    }

    private CandidateClass pickHotClass(List<CandidateClass> primary,
                                        List<CandidateClass> secondary,
                                        ThreadLocalRandom rng) {
        if (!primary.isEmpty() && (secondary.isEmpty() || rng.nextInt(100) < 72)) {
            return primary.get(rng.nextInt(primary.size()));
        }
        if (!secondary.isEmpty()) {
            return secondary.get(rng.nextInt(secondary.size()));
        }
        return null;
    }

    private boolean tryAccept(CandidateClass cand,
                              Set<String> usedCourses,
                              List<ClassMeeting> occupiedMeetings,
                              Map<Long, List<ClassMeeting>> meetingsByClass) {
        if (usedCourses.contains(cand.courseCode())) {
            return false;
        }
        List<ClassMeeting> candMeetings = meetingsByClass.getOrDefault(cand.id(), Collections.emptyList());
        if (!candMeetings.isEmpty() && timeConflictChecker.conflicts(occupiedMeetings, candMeetings)) {
            return false;
        }
        usedCourses.add(cand.courseCode());
        if (!candMeetings.isEmpty()) {
            occupiedMeetings.addAll(candMeetings);
        }
        return true;
    }

    private static String toJson(Object obj) {
        try {
            return JSON.writeValueAsString(obj);
        } catch (Exception ex) {
            return "{}";
        }
    }

    private record StudentAccountRow(long studentId, int totalPoints) {
    }

    private record CandidateClass(long id, String courseCode, String jxbmc, String courseName,
                                  String kzmc, int capacity, int availableSeats) {
    }
}
