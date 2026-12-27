package com.campus.event.repository;

import com.campus.event.domain.Campus;
import com.campus.event.domain.Tag;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class ReferenceRepository {

    private static final RowMapper<Campus> CAMPUS_MAPPER =
            (rs, rowNum) -> new Campus(rs.getLong("id"), rs.getString("code"), rs.getString("name"));
    private static final RowMapper<Tag> TAG_MAPPER =
            (rs, rowNum) -> new Tag(rs.getLong("id"), rs.getString("name"));

    private final JdbcTemplate jdbc;

    public ReferenceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Campus> findCampuses() {
        return jdbc.query("SELECT id, code, name FROM campus ORDER BY id", CAMPUS_MAPPER);
    }

    public Optional<Campus> findCampus(long id) {
        return jdbc.query("SELECT id, code, name FROM campus WHERE id = ?", CAMPUS_MAPPER, id)
                .stream().findFirst();
    }

    public List<Tag> findTags() {
        return jdbc.query("SELECT id, name FROM interest_tag ORDER BY id", TAG_MAPPER);
    }

    public List<Tag> findTagsByIds(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", ids.stream().map(id -> "?").toList());
        return jdbc.query("SELECT id, name FROM interest_tag WHERE id IN (" + placeholders + ") ORDER BY id",
                TAG_MAPPER, ids.toArray());
    }

    public List<Campus> findCampusesByIds(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", ids.stream().map(id -> "?").toList());
        return jdbc.query("SELECT id, code, name FROM campus WHERE id IN (" + placeholders + ") ORDER BY id",
                CAMPUS_MAPPER, ids.toArray());
    }
}
