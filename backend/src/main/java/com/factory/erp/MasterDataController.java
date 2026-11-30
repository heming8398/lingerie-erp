package com.factory.erp;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/api/v1")
public class MasterDataController {
    private final JdbcTemplate db;public MasterDataController(JdbcTemplate db){this.db=db;}
    record StyleInput(@NotBlank String styleNo,@NotBlank String name,Long customerId,String category){}
    record CodeName(@NotBlank String code,@NotBlank String name){}
    record SizeInput(@NotBlank String code,@NotBlank String name,Integer sortNo){}
    record MaterialInput(@NotBlank String code,@NotBlank String name,@NotBlank String category,@NotBlank String unit,Integer dormantDays){}
    record SupplierInput(@NotBlank String code,@NotBlank String name,String contact,String phone){}
    record SkuInput(@NotNull Long styleId,@NotNull Long colorId,@NotNull Long sizeId,@NotBlank String skuCode,String barcode){}
    @PostMapping("/styles") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> style(@Valid @RequestBody StyleInput r){var i=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("style").usingGeneratedKeyColumns("id").usingColumns("style_no","name","customer_id","category","status");Map<String,Object> v=new HashMap<>();v.put("style_no",r.styleNo());v.put("name",r.name());v.put("customer_id",r.customerId());v.put("category",r.category());v.put("status",1);Number id=i.executeAndReturnKey(v);return Map.of("id",id,"styleNo",r.styleNo());}
    @PostMapping("/colors") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> color(@Valid @RequestBody CodeName r){Number id=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("color").usingGeneratedKeyColumns("id").usingColumns("code","name").executeAndReturnKey(Map.of("code",r.code(),"name",r.name()));return Map.of("id",id,"code",r.code());}
    @PostMapping("/sizes") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> size(@Valid @RequestBody SizeInput r){Number id=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("size").usingGeneratedKeyColumns("id").usingColumns("code","name","sort_no").executeAndReturnKey(Map.of("code",r.code(),"name",r.name(),"sort_no",r.sortNo()==null?0:r.sortNo()));return Map.of("id",id,"code",r.code());}
    @PostMapping("/materials") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> material(@Valid @RequestBody MaterialInput r){Number id=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("material").usingGeneratedKeyColumns("id").usingColumns("code","name","category","unit","dormant_days","status").executeAndReturnKey(Map.of("code",r.code(),"name",r.name(),"category",r.category(),"unit",r.unit(),"dormant_days",r.dormantDays()==null?180:r.dormantDays(),"status",1));return Map.of("id",id,"code",r.code());}
    @PostMapping("/suppliers") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> supplier(@Valid @RequestBody SupplierInput r){Map<String,Object> v=new HashMap<>();v.put("code",r.code());v.put("name",r.name());v.put("contact",r.contact());v.put("phone",r.phone());v.put("status",1);Number id=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("supplier").usingGeneratedKeyColumns("id").usingColumns("code","name","contact","phone","status").executeAndReturnKey(v);return Map.of("id",id,"code",r.code());}
    @PostMapping("/skus") @Transactional @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> sku(@Valid @RequestBody SkuInput r){var style=db.queryForMap("SELECT id FROM style WHERE id=?",r.styleId());var color=db.queryForMap("SELECT id FROM color WHERE id=?",r.colorId());var size=db.queryForMap("SELECT id FROM size WHERE id=?",r.sizeId());String barcode=r.barcode()==null||r.barcode().isBlank()?"SKU"+UUID.randomUUID().toString().replace("-","").substring(0,16).toUpperCase(Locale.ROOT):r.barcode();Number id=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("style_sku").usingGeneratedKeyColumns("id").usingColumns("style_id","color_id","size_id","sku_code","barcode").executeAndReturnKey(Map.of("style_id",r.styleId(),"color_id",r.colorId(),"size_id",r.sizeId(),"sku_code",r.skuCode(),"barcode",barcode));return Map.of("id",id,"skuCode",r.skuCode(),"barcode",barcode);}
}
