package com.campus.event.web;

import com.campus.event.dto.Views;
import com.campus.event.security.UserPrincipal;
import com.campus.event.service.EnrollmentService;
import com.campus.event.service.RecommendationService;
import com.campus.event.service.StudentPreferenceService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/student")
public class StudentController {

    private final RecommendationService recommendationService;
    private final StudentPreferenceService studentPreferenceService;
    private final EnrollmentService enrollmentService;

    public StudentController(RecommendationService recommendationService,
                             StudentPreferenceService studentPreferenceService,
                             EnrollmentService enrollmentService) {
        this.recommendationService = recommendationService;
        this.studentPreferenceService = studentPreferenceService;
        this.enrollmentService = enrollmentService;
    }

    @GetMapping("/recommendations")
    public List<Views.RecommendationView> recommendations(@AuthenticationPrincipal UserPrincipal actor) {
        return recommendationService.recommendFor(actor);
    }

    @GetMapping("/recommendations/page")
    public Views.RecommendationPage recommendationPage(@AuthenticationPrincipal UserPrincipal actor,
                                                       @RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) Long campusId,
                                                       @RequestParam(required = false) Long tagId,
                                                       @RequestParam(required = false)
                                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
                                                       @RequestParam(required = false)
                                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
                                                       @RequestParam(required = false) String sort,
                                                       @RequestParam(required = false) String scope,
                                                       @RequestParam(required = false) Integer page,
                                                       @RequestParam(required = false) Integer size) {
        return recommendationService.recommendPage(actor, keyword, campusId, tagId, dateFrom, dateTo,
                sort, scope, page, size);
    }

    @GetMapping("/preferences")
    public Views.PreferenceView preferences(@AuthenticationPrincipal UserPrincipal actor) {
        return studentPreferenceService.getPreferences(actor);
    }

    @PutMapping("/preferences")
    public Views.PreferenceView updatePreferences(@AuthenticationPrincipal UserPrincipal actor,
                                                  @RequestBody Views.PreferenceUpdateRequest request) {
        return studentPreferenceService.updatePreferences(actor, request);
    }

    @GetMapping("/participations")
    public List<Views.ParticipationView> myParticipations(@AuthenticationPrincipal UserPrincipal actor) {
        return studentPreferenceService.myParticipations(actor);
    }

    @GetMapping("/participations/page")
    public Views.ParticipationPage participationPage(@AuthenticationPrincipal UserPrincipal actor,
                                                     @RequestParam(required = false) String keyword,
                                                     @RequestParam(required = false) String tab,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer size) {
        return studentPreferenceService.myParticipationsPage(actor, keyword, tab, page, size);
    }

    @PostMapping("/activities/{activityId}/register")
    public Views.EnrollmentResult register(@AuthenticationPrincipal UserPrincipal actor,
                                           @PathVariable long activityId) {
        return enrollmentService.register(actor, activityId);
    }

    @PostMapping("/activities/{activityId}/waitlist")
    public Views.EnrollmentResult joinWaitlist(@AuthenticationPrincipal UserPrincipal actor,
                                               @PathVariable long activityId) {
        return enrollmentService.joinWaitlist(actor, activityId);
    }

    @DeleteMapping("/activities/{activityId}/registration")
    public Views.EnrollmentResult cancel(@AuthenticationPrincipal UserPrincipal actor,
                                         @PathVariable long activityId) {
        return enrollmentService.cancelRegistration(actor, activityId);
    }

    @DeleteMapping("/activities/{activityId}/waitlist")
    public Views.EnrollmentResult leaveWaitlist(@AuthenticationPrincipal UserPrincipal actor,
                                                @PathVariable long activityId) {
        return enrollmentService.leaveWaitlist(actor, activityId);
    }
}
