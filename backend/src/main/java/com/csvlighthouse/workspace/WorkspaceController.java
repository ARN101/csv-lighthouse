package com.csvlighthouse.workspace;

import com.csvlighthouse.security.CurrentUser;
import com.csvlighthouse.workspace.dto.CreateWorkspaceRequest;
import com.csvlighthouse.workspace.dto.JoinRequest;
import com.csvlighthouse.workspace.dto.WorkspaceDto;
import com.csvlighthouse.workspace.dto.WorkspaceSummaryDto;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/workspaces")
public class WorkspaceController {

    private final WorkspaceService service;
    private final CurrentUser currentUser;

    public WorkspaceController(WorkspaceService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping
    public List<WorkspaceSummaryDto> list() {
        return service.list(currentUser.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkspaceDto create(@Valid @RequestBody CreateWorkspaceRequest request) {
        return service.create(currentUser.id(), request.name());
    }

    @GetMapping("/{id}")
    public WorkspaceDto get(@PathVariable Long id) {
        return service.get(id, currentUser.id());
    }

    @PostMapping("/join")
    public WorkspaceDto join(@Valid @RequestBody JoinRequest request) {
        return service.join(currentUser.id(), request.inviteCode());
    }

    @PostMapping("/{id}/invite-code")
    public WorkspaceDto regenerate(@PathVariable Long id) {
        return service.regenerateInviteCode(id, currentUser.id());
    }

    @DeleteMapping("/{id}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@PathVariable Long id, @PathVariable Long userId) {
        service.removeMember(id, userId, currentUser.id());
    }
}
