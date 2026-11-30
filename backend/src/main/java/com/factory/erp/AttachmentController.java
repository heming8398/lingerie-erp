package com.factory.erp;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.nio.file.*;
import java.util.*;

@RestController @RequestMapping("/api/v1/attachments")
public class AttachmentController {
    private final JdbcTemplate db;
    @Value("${ERP_UPLOAD_DIR:./data/uploads}") private String uploadDir;
    AttachmentController(JdbcTemplate db){this.db=db;}
    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @Transactional
    public Map<String,Object> upload(@RequestParam String entityType,@RequestParam long entityId,@RequestPart MultipartFile file,HttpServletRequest request){
        if(file.isEmpty()||file.getSize()>15L*1024*1024)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"文件为空或超过15MB");
        String original=Path.of(Objects.requireNonNullElse(file.getOriginalFilename(),"upload.bin")).getFileName().toString();
        String type=Objects.requireNonNullElse(file.getContentType(),"application/octet-stream");
        if(!Set.of("image/jpeg","image/png","image/webp","application/pdf","application/vnd.openxmlformats-officedocument.wordprocessingml.document").contains(type))throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"仅支持JPG、PNG、WEBP、PDF和DOCX");
        String key=UUID.randomUUID()+"-"+original;Path root=Path.of(uploadDir).toAbsolutePath().normalize();Path target=root.resolve(key).normalize();if(!target.startsWith(root))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"非法文件名");
        try{Files.createDirectories(root);file.transferTo(target);}catch(Exception e){throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"文件保存失败",e);}
        Long user=(Long)request.getAttribute("erp.userId");Number id;
        try{var insert=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("attachment").usingGeneratedKeyColumns("id").usingColumns("entity_type","entity_id","file_name","object_key","content_type","uploaded_by");Map<String,Object> v=new HashMap<>();v.put("entity_type",entityType);v.put("entity_id",entityId);v.put("file_name",original);v.put("object_key",key);v.put("content_type",type);v.put("uploaded_by",user);id=insert.executeAndReturnKey(v);}catch(Exception e){try{Files.deleteIfExists(target);}catch(Exception ignored){}throw e;}
        return Map.of("id",id,"fileName",original,"contentType",type,"downloadUrl","/api/v1/attachments/"+id);
    }
    @GetMapping("/{id}") public ResponseEntity<FileSystemResource> download(@PathVariable long id){var a=db.queryForMap("SELECT file_name,object_key,content_type FROM attachment WHERE id=?",id);Path root=Path.of(uploadDir).toAbsolutePath().normalize();Path file=root.resolve(String.valueOf(a.get("object_key"))).normalize();if(!file.startsWith(root)||!Files.isRegularFile(file))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"文件不存在");return ResponseEntity.ok().contentType(MediaType.parseMediaType(String.valueOf(a.get("content_type")))).header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(String.valueOf(a.get("file_name"))).build().toString()).body(new FileSystemResource(file));}
}
