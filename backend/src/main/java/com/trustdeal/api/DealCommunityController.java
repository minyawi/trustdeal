package com.trustdeal.api;

import com.trustdeal.deals.DealCommentDto;
import com.trustdeal.deals.DealCommunityService;
import com.trustdeal.deals.DealSocialDto;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/deals")
public class DealCommunityController {

    private final DealCommunityService communityService;

    public DealCommunityController(DealCommunityService communityService) {
        this.communityService = communityService;
    }

    @PostMapping("/{id}/vote")
    public DealSocialDto vote(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Object v = body == null ? null : body.get("value");
        int value = 1;
        if (v instanceof Number n) value = n.intValue();
        else if (v != null) try { value = Integer.parseInt(String.valueOf(v)); } catch (Exception ignored) {}
        String userId = body != null && body.get("userId") != null ? String.valueOf(body.get("userId")) : "demo";
        return communityService.vote(id, userId, value);
    }

    @GetMapping("/{id}/comments")
    public List<DealCommentDto> comments(@PathVariable Long id, @RequestParam(required = false) String userId) {
        return communityService.getComments(id, userId == null ? "demo" : userId);
    }

    @PostMapping("/{id}/comments")
    public DealCommentDto addComment(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String userId = body != null && body.get("userId") != null ? String.valueOf(body.get("userId")) : "demo";
        String author = body != null && body.get("authorName") != null ? String.valueOf(body.get("authorName")) : "Utilisateur";
        String content = body != null && body.get("content") != null ? String.valueOf(body.get("content")) : "";
        Long parentId = null;
        if (body != null && body.get("parentId") != null) {
            try { parentId = Long.valueOf(String.valueOf(body.get("parentId"))); } catch (Exception ignored) {}
        }
        return communityService.addComment(id, userId, author, content, parentId);
    }

    @PostMapping("/{id}/comments/{commentId}/like")
    public DealCommentDto likeComment(@PathVariable Long id, @PathVariable Long commentId, @RequestBody(required = false) Map<String, Object> body) {
        String userId = body != null && body.get("userId") != null ? String.valueOf(body.get("userId")) : "demo";
        return communityService.toggleLike(id, commentId, userId);
    }
}
