package com.campus.event.web;

import com.campus.event.dto.Views;
import com.campus.event.repository.ReferenceRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/meta")
public class MetaController {

    private final ReferenceRepository referenceRepository;

    public MetaController(ReferenceRepository referenceRepository) {
        this.referenceRepository = referenceRepository;
    }

    @GetMapping("/reference")
    public Views.ReferenceData reference() {
        return new Views.ReferenceData(referenceRepository.findCampuses(), referenceRepository.findTags(),
                List.of(1, 2, 3, 4));
    }
}
