package bd.hscsolution.catalog.controller;

import bd.hscsolution.media.MediaService;
import bd.hscsolution.media.MediaDtos;
import bd.hscsolution.security.AuthPrincipal;
import bd.hscsolution.security.AuditService;
import static bd.hscsolution.catalog.entity.AcademicEnums.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@RestController
@RequestMapping("/api/v1/admin/catalog/manage")
public class AdminCatalogManagementController {
  private final JdbcTemplate db; private final AuditService audit; private final MediaService media;
  public AdminCatalogManagementController(JdbcTemplate db, AuditService audit, MediaService media){this.db=db;this.audit=audit;this.media=media;}
  private UUID actor(AuthPrincipal p){return UUID.fromString(p.userId());}
  public record BookUpdate(@NotNull UUID subjectId,UUID paperId,@NotBlank @Size(max=240) String title,
                            @Size(max=240) String titleEn,@Size(max=240) String titleBn,
                            @Size(max=160) String publisher,@Size(max=30) String isbn){}
  public record ChapterUpdate(@NotNull UUID paperId,@NotBlank @Size(max=40) String code,
                              @NotBlank @Size(max=200) String title,@Size(max=200) String titleEn,
                              @Size(max=200) String titleBn,@Min(0) int displayOrder){}
  public record QuestionSourceUpdate(@Size(max=120) String sourceLabel, @Min(1950) @Max(2150) Short sourceYear){}
  public record QuestionClassificationUpdate(@NotBlank String questionType, String difficulty){}
  @PutMapping("/books/{id}") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')")
  public Map<String,Object> updateBook(@PathVariable UUID id,@Valid @RequestBody BookUpdate r,@AuthenticationPrincipal AuthPrincipal p){
    if(r.paperId()!=null && !Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from paper where id=? and subject_id=?)",Boolean.class,r.paperId(),r.subjectId()))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Selected paper does not belong to selected subject");
    int n=db.update("update book set subject_id=?,paper_id=?,title=?,title_en=?,title_bn=?,publisher=?,isbn=? where id=?",r.subjectId(),r.paperId(),r.title().trim(),r.titleEn(),r.titleBn(),r.publisher(),r.isbn(),id);
    if(n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Book not found");
    audit.record(actor(p),"CONTENT_UPDATE","BOOK",id,null,Map.of("title",r.title()));
    return book(id);
  }
  @GetMapping("/books/{id}") @PreAuthorize("hasAuthority('PERM_CONTENT_READ')") public Map<String,Object> book(@PathVariable UUID id){return db.query("select id,subject_id,paper_id,title,title_en,title_bn,publisher,isbn,cover_media_asset_id,is_active from book where id=?",rs->{if(!rs.next())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Book not found");Map<String,Object> m=new LinkedHashMap<>();m.put("id",rs.getObject(1));m.put("subjectId",rs.getObject(2));m.put("paperId",rs.getObject(3));m.put("title",rs.getString(4));m.put("titleEn",rs.getString(5));m.put("titleBn",rs.getString(6));m.put("publisher",rs.getString(7));m.put("isbn",rs.getString(8));m.put("coverMediaAssetId",rs.getObject(9));m.put("active",rs.getBoolean(10));return m;},id);}
  @PostMapping(value="/books/{id}/cover",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @PreAuthorize("hasAuthority('PERM_MEDIA_MANAGE')")
  public MediaDtos.MediaAssetResponse cover(@PathVariable UUID id,@RequestPart("file") MultipartFile file,@AuthenticationPrincipal AuthPrincipal p){
    if(!Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from book where id=?)",Boolean.class,id)))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Book not found");
    var asset=media.upload(file,"Book cover","Book cover image",actor(p));
    db.update("update book set cover_media_asset_id=? where id=?",asset.id(),id);
    audit.record(actor(p),"BOOK_COVER_UPDATE","BOOK",id,null,Map.of("mediaAssetId",asset.id().toString()));return asset;
  }
  @PostMapping(value="/papers/{id}/cover",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @PreAuthorize("hasAuthority('PERM_MEDIA_MANAGE')")
  public MediaDtos.MediaAssetResponse paperCover(@PathVariable UUID id,@RequestPart("file") MultipartFile file,@AuthenticationPrincipal AuthPrincipal p){
    if(!Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from paper where id=?)",Boolean.class,id)))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Paper not found");
    var asset=media.upload(file,"Paper cover","Paper cover image",actor(p));db.update("update paper set cover_media_asset_id=? where id=?",asset.id(),id);audit.record(actor(p),"PAPER_COVER_UPDATE","PAPER",id,null,Map.of("mediaAssetId",asset.id().toString()));return asset;
  }
  @PostMapping(value="/chapters/{id}/cover",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @PreAuthorize("hasAuthority('PERM_MEDIA_MANAGE')")
  public MediaDtos.MediaAssetResponse chapterCover(@PathVariable UUID id,@RequestPart("file") MultipartFile file,@AuthenticationPrincipal AuthPrincipal p){
    if(!Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from chapter where id=?)",Boolean.class,id)))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Chapter not found");
    var asset=media.upload(file,"Chapter cover","Chapter cover image",actor(p));db.update("update chapter set cover_media_asset_id=? where id=?",asset.id(),id);audit.record(actor(p),"CHAPTER_COVER_UPDATE","CHAPTER",id,null,Map.of("mediaAssetId",asset.id().toString()));return asset;
  }
  @DeleteMapping("/books/{id}") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')") public ResponseEntity<Void> archiveBook(@PathVariable UUID id,@AuthenticationPrincipal AuthPrincipal p){
    int n=db.update("update book set is_active=false where id=? and is_active=true",id);if(n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Active book not found");
    audit.record(actor(p),"CONTENT_ARCHIVE","BOOK",id,null,Map.of());return ResponseEntity.noContent().build();}
  @PostMapping("/books/{id}/restore") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')") public ResponseEntity<Void> restoreBook(@PathVariable UUID id,@AuthenticationPrincipal AuthPrincipal p){int n=db.update("update book set is_active=true where id=? and is_active=false",id);if(n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Archived book not found");audit.record(actor(p),"CONTENT_RESTORE","BOOK",id,null,Map.of());return ResponseEntity.noContent().build();}
  @PutMapping("/chapters/{id}") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')") public Map<String,Object> updateChapter(@PathVariable UUID id,@Valid @RequestBody ChapterUpdate r,@AuthenticationPrincipal AuthPrincipal p){
    if(!Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from paper where id=?)",Boolean.class,r.paperId())))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Selected paper does not exist");
    int n=db.update("update chapter set paper_id=?,code=?,title=?,title_en=?,title_bn=?,display_order=? where id=?",r.paperId(),r.code().trim().toUpperCase(Locale.ROOT),r.title().trim(),r.titleEn(),r.titleBn(),r.displayOrder(),id);
    if(n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Chapter not found");
    audit.record(actor(p),"CONTENT_UPDATE","CHAPTER",id,null,Map.of("paperId",r.paperId().toString(),"title",r.title()));return chapter(id);}
  @GetMapping("/chapters/{id}") @PreAuthorize("hasAuthority('PERM_CONTENT_READ')") public Map<String,Object> chapter(@PathVariable UUID id){return db.query("select id,paper_id,code,title,title_en,title_bn,display_order,is_active from chapter where id=?",rs->{if(!rs.next())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Chapter not found");Map<String,Object> m=new LinkedHashMap<>();m.put("id",rs.getObject(1));m.put("paperId",rs.getObject(2));m.put("code",rs.getString(3));m.put("title",rs.getString(4));m.put("titleEn",rs.getString(5));m.put("titleBn",rs.getString(6));m.put("displayOrder",rs.getInt(7));m.put("active",rs.getBoolean(8));return m;},id);}
  @DeleteMapping("/chapters/{id}") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')") public ResponseEntity<Void> archiveChapter(@PathVariable UUID id,@AuthenticationPrincipal AuthPrincipal p){int n=db.update("update chapter set is_active=false where id=? and is_active=true",id);if(n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Active chapter not found");audit.record(actor(p),"CONTENT_ARCHIVE","CHAPTER",id,null,Map.of());return ResponseEntity.noContent().build();}
  @PostMapping("/chapters/{id}/restore") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')") public ResponseEntity<Void> restoreChapter(@PathVariable UUID id,@AuthenticationPrincipal AuthPrincipal p){int n=db.update("update chapter set is_active=true where id=? and is_active=false",id);if(n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Archived chapter not found");audit.record(actor(p),"CONTENT_RESTORE","CHAPTER",id,null,Map.of());return ResponseEntity.noContent().build();}


  @PutMapping("/questions/{id}/classification") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')")
  public Map<String,Object> updateQuestionClassification(@PathVariable UUID id,@Valid @RequestBody QuestionClassificationUpdate r,@AuthenticationPrincipal AuthPrincipal p){
    QuestionType type;
    Difficulty difficulty;
    try {
      type = QuestionType.valueOf(r.questionType().trim().toUpperCase(Locale.ROOT));
      difficulty = r.difficulty()==null || r.difficulty().isBlank() ? null : Difficulty.valueOf(r.difficulty().trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported question type or difficulty");
    }
    Map<String,Object> before=db.query("select question_type,difficulty,status from question where id=?",rs->{if(!rs.next())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Question not found");Map<String,Object> m=new LinkedHashMap<>();m.put("questionType",rs.getString(1));m.put("difficulty",rs.getString(2));m.put("status",rs.getString(3));return m;},id);
    if ("PUBLISHED".equals(before.get("status")) || "ARCHIVED".equals(before.get("status")))
      throw new ResponseStatusException(HttpStatus.CONFLICT,"Question classification is locked while the question is published or archived.");
    db.update("update question set question_type=?,difficulty=? where id=?",type.name(),difficulty==null?null:difficulty.name(),id);
    audit.record(actor(p),"CONTENT_CLASSIFICATION_UPDATE","QUESTION",id,before,Map.of("questionType",type.name(),"difficulty",difficulty==null?"":difficulty.name()));
    return db.queryForMap("select id,question_type as \"questionType\",difficulty from question where id=?",id);
  }

  @GetMapping("/questions/{id}/source") @PreAuthorize("hasAuthority('PERM_CONTENT_READ')")
  public Map<String,Object> questionSource(@PathVariable UUID id){
    return db.query("select source_label,source_year from question where id=?",rs->{
      if(!rs.next()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Question not found");
      Map<String,Object> m=new LinkedHashMap<>();m.put("sourceLabel",rs.getString(1));m.put("sourceYear",rs.getObject(2));return m;
    },id);
  }
  @PutMapping("/questions/{id}/source") @PreAuthorize("hasAuthority('PERM_CONTENT_EDIT')")
  public Map<String,Object> updateQuestionSource(@PathVariable UUID id,@Valid @RequestBody QuestionSourceUpdate r,@AuthenticationPrincipal AuthPrincipal p){
    Map<String,Object> before=db.query("select source_label,source_year from question where id=?",rs->{if(!rs.next())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Question not found");Map<String,Object> m=new LinkedHashMap<>();m.put("sourceLabel",rs.getString(1));m.put("sourceYear",rs.getObject(2));return m;},id);
    int n=db.update("update question set source_label=?,source_year=? where id=?",
      r.sourceLabel()==null||r.sourceLabel().isBlank()?null:r.sourceLabel().trim(),r.sourceYear(),id);
    if(n==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Question not found");
    audit.record(actor(p),"CONTENT_UPDATE","QUESTION",id,before,Map.of("sourceLabel",r.sourceLabel()==null?"":r.sourceLabel(),"sourceYear",r.sourceYear()==null?"":r.sourceYear()));
    return db.queryForMap("select id,source_label as \"sourceLabel\",source_year as \"sourceYear\" from question where id=?",id);
  }
  @DeleteMapping("/questions/{id}") @PreAuthorize("hasAuthority('PERM_CONTENT_REVIEW')") public ResponseEntity<Void> archiveQuestion(@PathVariable UUID id,@AuthenticationPrincipal AuthPrincipal p){int n=db.update("update question set status='ARCHIVED' where id=? and status<>'ARCHIVED'",id);if(n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Question not found or already archived");audit.record(actor(p),"CONTENT_ARCHIVE","QUESTION",id,null,Map.of());return ResponseEntity.noContent().build();}
  @PostMapping("/questions/{id}/restore") @PreAuthorize("hasAuthority('PERM_CONTENT_REVIEW')") public ResponseEntity<Void> restoreQuestion(@PathVariable UUID id,@AuthenticationPrincipal AuthPrincipal p){int n=db.update("update question set status='DRAFT' where id=? and status='ARCHIVED'",id);if(n==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Archived question not found");audit.record(actor(p),"CONTENT_RESTORE","QUESTION",id,null,Map.of("status","DRAFT"));return ResponseEntity.noContent().build();}
}
