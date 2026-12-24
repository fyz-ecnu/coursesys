package com.example.coursesys.dto.response;

import java.util.List;

/**
 * 教务端一键仿真模拟选课响应（{@code POST /api/admin/rounds/{roundNo}/simulate}）。
 */
public record SimulateBidsResponse(
        int roundNo,
        int simulatedStudents,
        int bidsCreated,
        int hotClassCount,
        int oversubscribedClassCount,
        long durationMs,
        List<HotClassSummary> topHotClasses
) {
    public record HotClassSummary(
            long classId,
            String jxbmc,
            String courseName,
            String kzmc,
            int capacity,
            int availableSeats,
            int bidCount
    ) {
    }
}
