package com.csvlighthouse.activity;

import com.csvlighthouse.activity.dto.ActivityDto;
import com.csvlighthouse.activity.entity.ActivityLog;
import com.csvlighthouse.activity.repository.ActivityLogRepository;
import com.csvlighthouse.auth.entity.AppUser;
import com.csvlighthouse.auth.repository.AppUserRepository;
import com.csvlighthouse.workspace.MembershipGuard;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivityServiceImpl implements ActivityService {

    private final ActivityLogRepository logs;
    private final AppUserRepository users;
    private final MembershipGuard guard;

    public ActivityServiceImpl(ActivityLogRepository logs, AppUserRepository users, MembershipGuard guard) {
        this.logs = logs;
        this.users = users;
        this.guard = guard;
    }

    @Override
    @Transactional
    public void record(ActivityEvent e) {
        String details = e.getDetails();
        if (details != null && details.length() > 300) {
            details = details.substring(0, 300);
        }
        logs.save(new ActivityLog(e.getWorkspaceId(), e.getFileId(), e.getUserId(), e.getAction(), details));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActivityDto> list(Long workspaceId, Long userId, int page, int size) {
        guard.requireMember(workspaceId, userId);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<ActivityLog> items = logs.findByWorkspaceIdOrderByCreatedAtDescIdDesc(
                workspaceId, PageRequest.of(Math.max(page, 0), safeSize)).getContent();
        Map<Long, String> names = users.findAllById(items.stream().map(ActivityLog::getUserId).distinct().toList())
                .stream().collect(Collectors.toMap(AppUser::getId, AppUser::getName, (a, b) -> a));
        return items.stream().map(l -> new ActivityDto(l.getId(), l.getAction(), l.getDetails(), l.getUserId(),
                names.getOrDefault(l.getUserId(), "Unknown"), l.getFileId(), l.getCreatedAt())).toList();
    }
}
