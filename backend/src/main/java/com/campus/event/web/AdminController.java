package com.campus.event.web;

import com.campus.event.common.ApiException;
import com.campus.event.domain.Enums.ActivityStatus;
import com.campus.event.dto.Views;
import com.campus.event.security.UserPrincipal;
import com.campus.event.service.ActivityService;
import com.campus.event.service.StatisticsService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final ActivityService activityService;
    private final StatisticsService statisticsService;

    public AdminController(ActivityService activityService, StatisticsService statisticsService) {
        this.activityService = activityService;
        this.statisticsService = statisticsService;
    }

    @GetMapping("/activities")
    public List<Views.ActivityView> activities(@AuthenticationPrincipal UserPrincipal actor,
                                               @RequestParam(required = false) String status) {
        ActivityStatus parsed = null;
        if (status != null && !status.isBlank()) {
            try {
                parsed = ActivityStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw ApiException.badRequest("INVALID_STATUS_FILTER", "活动状态筛选值不合法");
            }
        }
        return activityService.listForAdmin(actor, parsed);
    }

    @GetMapping("/activities/page")
    public Views.ActivityPage activitiesPage(@AuthenticationPrincipal UserPrincipal actor,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) Integer page,
                                             @RequestParam(required = false) Integer size) {
        return activityService.pageForAdmin(actor, keyword, status, page, size);
    }

    @PostMapping("/activities/{id}/approve")
    public Views.ActivityView approve(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long id) {
        return activityService.approve(actor, id);
    }

    @PostMapping("/activities/{id}/reject")
    public Views.ActivityView reject(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long id,
                                     @RequestBody Views.RejectRequest request) {
        return activityService.reject(actor, id, request == null ? null : request.reason());
    }

    @GetMapping("/statistics")
    public Views.CampusStatistics statistics(@AuthenticationPrincipal UserPrincipal actor,
                                             @RequestParam(required = false)
                                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                             @RequestParam(required = false)
                                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return statisticsService.statisticsForCampus(actor.getCampusId(), from, to);
    }
}
