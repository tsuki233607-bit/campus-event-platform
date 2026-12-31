package com.campus.event.web;

import com.campus.event.dto.Views;
import com.campus.event.security.UserPrincipal;
import com.campus.event.service.ActivityService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/organizer/activities")
public class OrganizerController {

    private final ActivityService activityService;

    public OrganizerController(ActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    public List<Views.ActivityView> list(@AuthenticationPrincipal UserPrincipal actor) {
        return activityService.listForOrganizer(actor);
    }

    @GetMapping("/page")
    public Views.ActivityPage page(@AuthenticationPrincipal UserPrincipal actor,
                                   @RequestParam(required = false) String keyword,
                                   @RequestParam(required = false) String status,
                                   @RequestParam(required = false) Integer page,
                                   @RequestParam(required = false) Integer size) {
        return activityService.pageForOrganizer(actor, keyword, status, page, size);
    }

    @PostMapping
    public ResponseEntity<Views.ActivityView> create(@AuthenticationPrincipal UserPrincipal actor,
                                                     @RequestBody Views.ActivityRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(activityService.create(actor, request));
    }

    @GetMapping("/{id}")
    public Views.ActivityView detail(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long id) {
        return activityService.getForOrganizer(actor, id);
    }

    @PutMapping("/{id}")
    public Views.ActivityView update(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long id,
                                     @RequestBody Views.ActivityRequest request) {
        return activityService.update(actor, id, request);
    }

    @PostMapping("/{id}/submit")
    public Views.ActivityView submit(@AuthenticationPrincipal UserPrincipal actor, @PathVariable long id) {
        return activityService.submit(actor, id);
    }

    @GetMapping("/{id}/participants")
    public Views.ParticipantsView participants(@AuthenticationPrincipal UserPrincipal actor,
                                               @PathVariable long id) {
        return activityService.participants(actor, id);
    }
}
