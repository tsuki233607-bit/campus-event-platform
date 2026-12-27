package com.campus.event.service;

import com.campus.event.common.ApiException;
import com.campus.event.domain.AppUser;
import com.campus.event.domain.Activity;
import com.campus.event.domain.Enums.ParticipationStatus;
import com.campus.event.domain.OperationLog;
import com.campus.event.domain.Participation;
import com.campus.event.domain.Tag;
import com.campus.event.dto.Views;
import com.campus.event.repository.ActivityRepository;
import com.campus.event.repository.ParticipationRepository;
import com.campus.event.repository.ReferenceRepository;
import com.campus.event.repository.UserRepository;
import com.campus.event.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class StudentPreferenceService {

    private static final int MAX_AVAILABILITY_SLOTS = 100;

    private final UserRepository userRepository;
    private final ReferenceRepository referenceRepository;
    private final ParticipationRepository participationRepository;
    private final ActivityRepository activityRepository;
    private final Clock clock;

    public StudentPreferenceService(UserRepository userRepository,
                                    ReferenceRepository referenceRepository,
                                    ParticipationRepository participationRepository,
                                    ActivityRepository activityRepository,
                                    Clock clock) {
        this.userRepository = userRepository;
        this.referenceRepository = referenceRepository;
        this.participationRepository = participationRepository;
        this.activityRepository = activityRepository;
        this.clock = clock;
    }

    public Views.PreferenceView getPreferences(UserPrincipal actor) {
        return new Views.PreferenceView(userRepository.findInterestTags(actor.getId()),
                userRepository.findAvailabilities(actor.getId()));
    }

    @Transactional
    public Views.PreferenceView updatePreferences(UserPrincipal actor, Views.PreferenceUpdateRequest request) {
        if (request == null) {
            throw ApiException.badRequest("BAD_REQUEST", "请提交兴趣与空闲时段");
        }
        Set<Long> tagIds = new LinkedHashSet<>();
        List<Long> requestedTags = request.interestTagIds() == null ? List.of() : request.interestTagIds();
        for (Long id : requestedTags) {
            if (id != null) {
                tagIds.add(id);
            }
        }
        List<Long> normalizedTags = new ArrayList<>(tagIds);
        List<Tag> tags = referenceRepository.findTagsByIds(normalizedTags);
        if (tags.size() != normalizedTags.size()) {
            throw ApiException.badRequest("UNKNOWN_TAG", "选择的兴趣标签不存在，请刷新后重试");
        }

        List<Views.AvailabilityInput> inputs =
                request.availabilities() == null ? List.of() : request.availabilities();
        if (inputs.size() > MAX_AVAILABILITY_SLOTS) {
            throw ApiException.badRequest("TOO_MANY_AVAILABILITY_SLOTS", "空闲时段最多填写" + MAX_AVAILABILITY_SLOTS + "段");
        }
        List<Views.AvailabilityInput> normalizedSlots = new ArrayList<>();
        for (Views.AvailabilityInput slot : inputs) {
            if (slot == null || slot.startAt() == null || slot.endAt() == null) {
                throw ApiException.badRequest("INVALID_AVAILABILITY", "空闲时段需同时填写开始和结束时间");
            }
            if (!slot.startAt().isBefore(slot.endAt())) {
                throw ApiException.badRequest("INVALID_AVAILABILITY", "空闲时段的结束时间必须晚于开始时间");
            }
            normalizedSlots.add(new Views.AvailabilityInput(
                    slot.startAt().truncatedTo(ChronoUnit.MINUTES),
                    slot.endAt().truncatedTo(ChronoUnit.MINUTES)));
        }
        userRepository.replacePreferences(actor.getId(), normalizedTags, normalizedSlots);
        return getPreferences(actor);
    }

    public List<Views.ParticipationView> myParticipations(UserPrincipal actor) {
        AppUser student = userRepository.findById(actor.getId())
                .orElseThrow(() -> ApiException.unauthorized("UNAUTHORIZED", "用户不存在"));
        LocalDateTime now = LocalDateTime.now(clock).withNano(0);
        List<Views.ParticipationView> result = new ArrayList<>();
        for (Participation row : participationRepository.findByStudent(actor.getId())) {
            Activity activity = activityRepository.findById(row.activityId()).orElse(null);
            if (activity == null) {
                continue;
            }
            boolean open = !now.isBefore(activity.regStartAt()) && now.isBefore(activity.regEndAt());
            String reasonCode = null;
            String reasonDetail = null;
            if (row.status() == ParticipationStatus.SKIPPED) {
                OperationLog latest = participationRepository.findLatestReason(row.activityId(), actor.getId()).orElse(null);
                if (latest != null) {
                    reasonCode = latest.reasonCode();
                    reasonDetail = latest.detail();
                }
            }
            result.add(new Views.ParticipationView(row.id(), activity.id(), activity.title(),
                    activity.campusName(), activity.organizerName(), activity.startAt(), activity.endAt(),
                    activity.regStartAt(), activity.regEndAt(), activity.capacity(), row.status(),
                    row.queueTicket(), row.updatedAt(), reasonCode, reasonDetail,
                    row.status() == ParticipationStatus.CONFIRMED && open,
                    row.status() == ParticipationStatus.WAITLISTED && open));
        }
        return result;
    }
}
