package com.example.coursesys.controller;

import com.example.coursesys.common.api.ApiResponse;
import com.example.coursesys.common.api.ErrorCode;
import com.example.coursesys.common.exception.BusinessException;
import com.example.coursesys.dto.response.DrawResponse;
import com.example.coursesys.dto.response.ReleasePendingResponse;
import com.example.coursesys.dto.response.RoundActionResponse;
import com.example.coursesys.dto.response.SimulateBidsResponse;
import com.example.coursesys.security.LoginUser;
import com.example.coursesys.service.concurrency.ReleaseService;
import com.example.coursesys.service.selection.BidSimulationService;
import com.example.coursesys.service.selection.RoundService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/rounds")
@RequiredArgsConstructor
public class AdminRoundController {

    private final RoundService roundService;
    private final ReleaseService releaseService;
    private final BidSimulationService bidSimulationService;

    @PostMapping("/{roundNo}/start")
    public ApiResponse<RoundActionResponse> start(@PathVariable int roundNo,
                                                  @AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(roundService.startRound(roundNo, operatorId(loginUser)));
    }

    @PostMapping("/{roundNo}/close")
    public ApiResponse<RoundActionResponse> close(@PathVariable int roundNo,
                                                  @AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(roundService.closeRound(roundNo, operatorId(loginUser)));
    }

    @PostMapping("/{roundNo}/draw")
    public ApiResponse<DrawResponse> draw(@PathVariable int roundNo,
                                          @AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(roundService.drawRound(roundNo, operatorId(loginUser)));
    }

    @PostMapping("/{roundNo}/publish")
    public ApiResponse<RoundActionResponse> publish(@PathVariable int roundNo,
                                                    @AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(roundService.publishRound(roundNo, operatorId(loginUser)));
    }

    @PostMapping("/{roundNo}/simulate")
    public ApiResponse<SimulateBidsResponse> simulate(
            @PathVariable int roundNo,
            @RequestParam(defaultValue = "600") int studentCount,
            @AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(
                bidSimulationService.simulateBids(roundNo, studentCount, operatorId(loginUser)));
    }

    @PostMapping("/3/release-pending")
    public ApiResponse<ReleasePendingResponse> releasePending(
            @AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.ok(releaseService.releasePending(operatorId(loginUser)));
    }

    private static long operatorId(LoginUser loginUser) {
        if (loginUser == null || loginUser.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return loginUser.getUserId();
    }
}
