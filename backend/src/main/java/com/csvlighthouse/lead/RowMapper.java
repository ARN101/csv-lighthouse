package com.csvlighthouse.lead;

import com.csvlighthouse.auth.entity.AppUser;
import com.csvlighthouse.auth.repository.AppUserRepository;
import com.csvlighthouse.lead.dto.RowDto;
import com.csvlighthouse.lead.entity.LeadRow;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;

/** Converts LeadRow entities to RowDto (controllers never see entities). */
@Component
public class RowMapper {

    private final AppUserRepository users;

    public RowMapper(AppUserRepository users) {
        this.users = users;
    }

    public List<RowDto> toDtos(Collection<LeadRow> rows) {
        Map<Long, String> names = new HashMap<>();
        List<Long> ids = rows.stream().map(LeadRow::getUpdatedBy).filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            for (AppUser u : users.findAllById(ids)) {
                names.put(u.getId(), u.getName());
            }
        }
        return rows.stream().map(r -> toDto(r, names.get(r.getUpdatedBy()))).toList();
    }

    public RowDto toDto(LeadRow row) {
        String name = row.getUpdatedBy() == null ? null
                : users.findById(row.getUpdatedBy()).map(AppUser::getName).orElse(null);
        return toDto(row, name);
    }

    private RowDto toDto(LeadRow r, String updatedByName) {
        return new RowDto(r.getId(), r.getPosition(), r.getData(), r.getStatus() == null ? null : r.getStatus().name(),
                r.isVisited(), r.getVersion(), r.getUpdatedBy(), updatedByName, r.getUpdatedAt(), r.isDeleted());
    }
}
