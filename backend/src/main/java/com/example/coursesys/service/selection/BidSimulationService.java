package com.example.coursesys.service.selection;

import com.example.coursesys.dto.response.SimulateBidsResponse;

/**
 * 教务端一键仿真模拟选课服务（第 1/2 轮批量生成真实感志愿投点）。
 */
public interface BidSimulationService {

    SimulateBidsResponse simulateBids(int roundNo, int studentCount, long operatorId);
}
