package bd.hscsolution.content;

import bd.hscsolution.security.AuthPrincipal;
import bd.hscsolution.security.AuditService;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@RestController
@RequestMapping("/api/v1/admin/chapters")
public class AdminChapterContentController {
    private final BlockContentService service; private final JdbcTemplate db; private final AuditService audit;
    public AdminChapterContentController(BlockContentService service,JdbcTemplate db,AuditService audit){this.service=service;this.db=db;this.audit=audit;}
    private UUID actor(AuthPrincipal p){return UUID.fromString(p.userId());}

    @GetMapping("/{chapterId}/content") @PreAuthorize("hasAuthority('PERM_CONTENT_READ')")
    public Map<String,Object> tree(@PathVariable UUID chapterId){
        Map<String,Object> chapter=db.query("select c.id,c.code,c.title,c.title_en chapter_title_en,c.title_bn chapter_title_bn,c.display_order,p.id paper_id,p.name paper_name,p.cover_media_asset_id paper_cover_media_asset_id,c.cover_media_asset_id chapter_cover_media_asset_id,b.id book_id,b.title book_title,b.title_en book_title_en,b.title_bn book_title_bn,s.id subject_id,s.name subject_name from chapter c join paper p on p.id=c.paper_id left join book b on (b.paper_id=p.id or (b.paper_id is null and b.subject_id=p.subject_id)) left join subject s on s.id=p.subject_id where c.id=? order by b.title limit 1",rs->{if(!rs.next())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Chapter not found");Map<String,Object> m=new LinkedHashMap<>();m.put("id",rs.getObject("id"));m.put("code",rs.getString("code"));m.put("title",rs.getString("title"));m.put("titleEn",rs.getString("chapter_title_en"));m.put("titleBn",rs.getString("chapter_title_bn"));m.put("displayOrder",rs.getInt("display_order"));m.put("paperId",rs.getObject("paper_id"));m.put("paperName",rs.getString("paper_name"));m.put("paperCoverMediaAssetId",rs.getObject("paper_cover_media_asset_id"));m.put("chapterCoverMediaAssetId",rs.getObject("chapter_cover_media_asset_id"));m.put("bookId",rs.getObject("book_id"));m.put("bookTitle",rs.getString("book_title"));m.put("bookTitleEn",rs.getString("book_title_en"));m.put("bookTitleBn",rs.getString("book_title_bn"));m.put("subjectId",rs.getObject("subject_id"));m.put("subjectName",rs.getString("subject_name"));return m;},chapterId);
        return Map.of("chapter",chapter,"blocks",service.chapterTree(chapterId));
    }
    @PostMapping("/{chapterId}/blocks") @PreAuthorize("hasAuthority('PERM_CONTENT_CREATE')")
    public Map<String,Object> createBlock(@PathVariable UUID chapterId,@RequestBody JsonNode body,@AuthenticationPrincipal AuthPrincipal p){UUID id=service.createBlock(chapterId,body,actor(p));audit.record(actor(p),"CONTENT_BLOCK_CREATE","CONTENT_BLOCK",id,null,Map.of("chapterId",chapterId,"blockType",body.path("blockType").asText("")));return Map.of("id",id);}
    @PostMapping("/blocks/{blockId}/items") @PreAuthorize("hasAuthority('PERM_CONTENT_CREATE')")
    public Map<String,Object> createItem(@PathVariable UUID blockId,@RequestBody JsonNode body,@AuthenticationPrincipal AuthPrincipal p){UUID id=service.createItem(blockId,body);audit.record(actor(p),"CONTENT_ITEM_CREATE","CONTENT_ITEM",id,null,Map.of("blockId",blockId,"nodeType",body.path("nodeType").asText("")));return Map.of("id",id);}
    @PutMapping("/{chapterId}/blocks/order") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')")
    public Map<String,Object> reorder(@PathVariable UUID chapterId,@RequestBody ReorderRequest request,@AuthenticationPrincipal AuthPrincipal p){service.reorderBlocks(chapterId,request.blockIds());audit.record(actor(p),"CONTENT_BLOCK_REORDER","CHAPTER",chapterId,null,Map.of("count",request.blockIds().size()));return Map.of("updated",request.blockIds().size());}
    @PutMapping("/blocks/{blockId}") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')")
    public Map<String,Object> updateBlock(@PathVariable UUID blockId,@RequestBody JsonNode body,@AuthenticationPrincipal AuthPrincipal p){service.updateBlock(blockId,body);audit.record(actor(p),"CONTENT_BLOCK_EDIT","CONTENT_BLOCK",blockId,null,Map.of("title",body.path("title").asText("")));return Map.of("updated",true);}
    @PutMapping("/blocks/{blockId}/items/order") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')")
    public Map<String,Object> reorderItems(@PathVariable UUID blockId,@RequestBody ItemReorderRequest request,@AuthenticationPrincipal AuthPrincipal p){service.reorderItems(blockId,request.parentItemId(),request.itemIds());audit.record(actor(p),"CONTENT_ITEM_REORDER","CONTENT_BLOCK",blockId,null,Map.of("count",request.itemIds().size()));return Map.of("updated",request.itemIds().size());}
    @PostMapping("/blocks/{blockId}/submit") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')")
    public Map<String,Object> submitBlock(@PathVariable UUID blockId,@AuthenticationPrincipal AuthPrincipal p){int n=db.update("update content_block set status='SUBMITTED',updated_at=now() where id=? and status in ('DRAFT','CHANGES_REQUESTED')",blockId);if(n==0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Block cannot be submitted from its current state");audit.record(actor(p),"CONTENT_BLOCK_SUBMIT","CONTENT_BLOCK",blockId,null,Map.of());return Map.of("status","SUBMITTED");}
    @PostMapping("/blocks/{blockId}/review") @PreAuthorize("hasAuthority('PERM_CONTENT_REVIEW')")
    public Map<String,Object> reviewBlock(@PathVariable UUID blockId,@RequestBody BlockReviewRequest request,@AuthenticationPrincipal AuthPrincipal p){if(request.targetStatus()==null||!Set.of("APPROVED","CHANGES_REQUESTED").contains(request.targetStatus()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Review target must be APPROVED or CHANGES_REQUESTED");int n=db.update("update content_block set status=?,updated_at=now() where id=? and status='SUBMITTED'",request.targetStatus(),blockId);if(n==0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Only submitted blocks can be reviewed");audit.record(actor(p),"CONTENT_BLOCK_"+request.targetStatus(),"CONTENT_BLOCK",blockId,null,Map.of("note",request.note()==null?"":request.note()));return Map.of("status",request.targetStatus());}
    @PostMapping("/blocks/{blockId}/publish") @PreAuthorize("hasAuthority('PERM_CONTENT_PUBLISH')")
    @org.springframework.transaction.annotation.Transactional
    public Map<String,Object> publishBlock(@PathVariable UUID blockId,@AuthenticationPrincipal AuthPrincipal p){if(!Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from content_block where id=? and status='APPROVED')",Boolean.class,blockId)))throw new ResponseStatusException(HttpStatus.CONFLICT,"Only approved blocks can be published");Integer pending=db.queryForObject("select count(*) from content_item ci where ci.block_id=? and ci.question_id is not null and not exists(select 1 from question_language_state qls where qls.question_id=ci.question_id and qls.status='PUBLISHED' and qls.published_version_id is not null)",Integer.class,blockId);if(pending!=null&&pending>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Publish at least one language version for every question in this block before publishing the block");db.update("update content_block set status='PUBLISHED',updated_at=now() where id=?",blockId);audit.record(actor(p),"CONTENT_BLOCK_PUBLISH","CONTENT_BLOCK",blockId,null,Map.of());return Map.of("status","PUBLISHED");}
    @PostMapping("/blocks/{blockId}/archive") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')")
    public Map<String,Object> archive(@PathVariable UUID blockId,@AuthenticationPrincipal AuthPrincipal p){int n=db.update("update content_block set status='ARCHIVED',updated_at=now() where id=? and status<>'ARCHIVED'",blockId);if(n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Active block not found");audit.record(actor(p),"CONTENT_BLOCK_ARCHIVE","CONTENT_BLOCK",blockId,null,Map.of());return Map.of("archived",true);}
    @PostMapping("/{chapterId}/packages/validate") @PreAuthorize("hasAuthority('PERM_CONTENT_CREATE')")
    public Map<String,Object> validate(@PathVariable UUID chapterId,@RequestBody JsonNode body){return service.validatePackage(body,chapterId);}
    @PostMapping("/{chapterId}/packages/import") @PreAuthorize("hasAuthority('PERM_CONTENT_CREATE')")
    public Map<String,Object> importPackage(@PathVariable UUID chapterId,@RequestBody PackageImportRequest request,@AuthenticationPrincipal AuthPrincipal p){Map<String,Object> result=service.importPackage(request.packageJson(),chapterId,actor(p),request.mode()==null?"CREATE_ONLY":request.mode(),request.submitForReview(),request.idempotencyKey());audit.record(actor(p),"CHAPTER_PACKAGE_IMPORT","CHAPTER",chapterId,null,result);return result;}
    @PostMapping(value="/{chapterId}/packages/zip/validate",consumes=org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE) @PreAuthorize("hasAuthority('PERM_CONTENT_CREATE') and hasAuthority('PERM_MEDIA_MANAGE')")
    public Map<String,Object> validateZip(@PathVariable UUID chapterId,@RequestPart("file") org.springframework.web.multipart.MultipartFile file){return service.validateZip(file,chapterId);}
    @PostMapping(value="/{chapterId}/packages/zip",consumes=org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE) @PreAuthorize("hasAuthority('PERM_CONTENT_CREATE') and hasAuthority('PERM_MEDIA_MANAGE')")
    public Map<String,Object> importZip(@PathVariable UUID chapterId,@RequestPart("file") org.springframework.web.multipart.MultipartFile file,@RequestParam(defaultValue="CREATE_ONLY") String mode,@RequestParam(defaultValue="true") boolean submitForReview,@RequestParam(required=false) String idempotencyKey,@AuthenticationPrincipal AuthPrincipal p){Map<String,Object> result=service.importZip(file,chapterId,actor(p),mode,submitForReview,idempotencyKey);audit.record(actor(p),"CHAPTER_PACKAGE_ZIP_IMPORT","CHAPTER",chapterId,null,result);return result;}
    public record ReorderRequest(List<UUID> blockIds){}
    public record ItemReorderRequest(UUID parentItemId,List<UUID> itemIds){}
    public record BlockReviewRequest(String targetStatus,String note){}
    public record PackageImportRequest(JsonNode packageJson,String mode,boolean submitForReview,String idempotencyKey){}
}
