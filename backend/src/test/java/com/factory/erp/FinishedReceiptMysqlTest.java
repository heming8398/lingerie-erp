package com.factory.erp;

import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="DB_URL", matches="jdbc:mysql://127[.]0[.]0[.]1:13306/lingerie_erp_concurrency_[a-f0-9]+")
class FinishedReceiptMysqlTest {
    @Autowired JdbcTemplate db;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired OperationsController operations;
    @Autowired ProductionResourceController resources;
    @Autowired SalesBomController sales;
    @Autowired WorkflowController workflow;
    @Autowired ExtendedModulesController purchasing;

    @Test void onlyOneConcurrentReceiptConsumesTheSameInspection() throws Exception {
        db.update("INSERT INTO style(id,style_no,name) VALUES(1,'TEST','Test')");
        db.update("INSERT INTO color(id,code,name) VALUES(1,'BLACK','Black')");
        db.update("INSERT INTO size(id,code,name) VALUES(1,'M','M')");
        db.update("INSERT INTO style_sku(id,style_id,color_id,size_id,sku_code) VALUES(1,1,1,1,'TEST-BLACK-M')");
        db.update("INSERT INTO bom(id,style_id,version_no) VALUES(1,1,1)");
        db.update("INSERT INTO production_order(id,order_no,bom_id) VALUES(1,'TEST',1)");
        db.update("INSERT INTO production_order_line(id,production_order_id,sku_id,planned_qty,good_qty) VALUES(1,1,1,20,20)");
        db.update("INSERT INTO wip_balance(production_line_id,operation_id,good_qty) SELECT 1,id,20 FROM operation ORDER BY sequence_no DESC LIMIT 1");
        db.update("INSERT INTO quality_inspection(id,production_line_id,inspection_type,inspected_qty,passed_qty,result) VALUES(1,1,'FINAL',10,10,'PASS')");
        var start = new CyclicBarrier(2);
        Callable<Integer> receive = () -> {
            start.await(10, TimeUnit.SECONDS);
            try {
                operations.receiveFinished(new OperationsController.Receipt(1L,1L,10,1L,"BATCH-A","RACK-01"));
                return 200;
            } catch (ResponseStatusException ex) {
                return ex.getStatusCode().value();
            }
        };
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(receive);
            var second = pool.submit(receive);
            assertEquals(java.util.List.of(200,409),
                    java.util.stream.Stream.of(first.get(15,TimeUnit.SECONDS),second.get(15,TimeUnit.SECONDS)).sorted().toList());
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM finished_receipt",Integer.class));
        assertEquals(10, db.queryForObject("SELECT good_qty FROM wip_balance",Integer.class));
        assertEquals(10, db.queryForObject("SELECT quantity FROM inventory_balance WHERE item_type='FINISHED'",Integer.class));
        db.update("INSERT INTO app_user(id,username,display_name,password_hash) VALUES(1,'lead-a','A','unused'),(2,'lead-b','B','unused'),(3,'worker','Worker','unused'),(4,'finance','Finance','unused')");
        db.update("INSERT INTO user_role(user_id,role_id) SELECT 1,id FROM role WHERE code='LEADER'");
        db.update("INSERT INTO user_role(user_id,role_id) SELECT 2,id FROM role WHERE code='LEADER'");
        db.update("INSERT INTO user_role(user_id,role_id) SELECT 4,id FROM role WHERE code='FINANCE'");
        for (int id : new int[]{1,2,4}) {
            db.update("INSERT INTO app_session(token_hash,user_id,expires_at) VALUES(?,?,DATE_ADD(NOW(),INTERVAL 1 HOUR))",AuthController.sha("test-"+id),id);
        }
        db.update("INSERT INTO work_team_member(worker_id,leader_id) VALUES(3,1)");
        db.update("INSERT INTO production_order(id,order_no,bom_id) VALUES(2,'CAPACITY-TEST',1)");
        db.update("INSERT INTO production_order_line(id,production_order_id,sku_id,planned_qty) VALUES(2,2,1,20)");
        db.update("INSERT INTO production_resource(id,resource_type,code,name,daily_capacity) VALUES(1,'TEAM','A','A',20),(2,'MACHINE','M','M',20)");
        var day=java.time.LocalDate.of(2026,11,27);
        var allocation=new ProductionResourceController.Booking(1L,2L,day,day,1);
        resources.book(1,allocation,1);
        assertEquals(409,assertThrows(ResponseStatusException.class,()->resources.book(2,allocation,1)).getStatusCode().value());
        assertEquals(0,resources.bookings(2).size());
        assertEquals(2,resources.bookings(1).size());
        db.update("INSERT INTO work_report(id,report_no,production_order_id,production_line_id,operation_id,worker_id,good_qty,piece_rate) SELECT 1,'A1',1,1,id,3,1,1 FROM operation ORDER BY sequence_no LIMIT 1");
        var get = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/reports/pending");
        mvc.perform(get.header("Authorization","Bearer test-2")).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().json("[]"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/reports/1/approve").header("Authorization","Bearer test-2"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isConflict());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/reports/1/reject").header("Authorization","Bearer test-1").contentType("application/json").content("{\"reason\":\"test\"}"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        assertEquals("REJECTED",db.queryForObject("SELECT status FROM work_report WHERE id=1",String.class));

        db.update("INSERT INTO customer(id,code,name) VALUES(1,'BUYER','Buyer')");
        db.update("INSERT INTO sales_order(id,order_no,customer_id) VALUES(1,'SALES-TEST',1)");
        db.update("INSERT INTO sales_order_line(order_id,sku_id,quantity,unit_price) VALUES(1,1,2,5)");
        db.update("INSERT INTO sales_order(id,order_no,customer_id) VALUES(2,'SALES-OTHER',1)");
        db.update("INSERT INTO sales_order_line(order_id,sku_id,quantity,unit_price) VALUES(2,1,10,5)");
        long batchId=db.queryForObject("SELECT id FROM finished_stock_batch",Long.class);
        workflow.reserve(new WorkflowController.Reserve(2L,1L,8,batchId));
        workflow.reserve(new WorkflowController.Reserve(1L,1L,2,batchId));
        assertEquals(409,assertThrows(ResponseStatusException.class,
                ()->workflow.reserve(new WorkflowController.Reserve(2L,1L,1,batchId))).getStatusCode().value());
        sales.ship(new SalesBomController.CreateShipment("SHIP-TEST",1L,java.util.List.of(new SalesBomController.ShipLine(1L,2))));
        assertEquals(8,db.queryForObject("SELECT quantity FROM inventory_reservation WHERE order_id=2 AND status='ACTIVE'",Integer.class));
        assertEquals(10,db.queryForObject("SELECT debit FROM finance_entry WHERE source_type='SHIPMENT'",Integer.class));
        assertEquals(8,db.queryForObject("SELECT quantity FROM finished_stock_batch WHERE batch_code='BATCH-A' AND bin_code='RACK-01'",Integer.class));
        assertEquals(2,db.queryForObject("SELECT quantity FROM finished_shipment_allocation",Integer.class));
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM finished_receipt_batch",Integer.class));
        db.update("INSERT INTO supplier(id,code,name) VALUES(1,'SUPPLIER','Supplier')");
        db.update("INSERT INTO material(id,code,name,category,unit) VALUES(1,'FABRIC','Fabric','FABRIC','m')");
        db.update("INSERT INTO purchase_order(id,po_no,supplier_id,status) VALUES(1,'PURCHASE-TEST',1,'APPROVED')");
        db.update("INSERT INTO purchase_order_line(id,purchase_order_id,material_id,ordered_qty,unit_cost) VALUES(1,1,1,5,3)");
        purchasing.purchaseReceipt(new ExtendedModulesController.PurchaseReceipt(1L,"LOT-TEST",null,null,5));
        assertEquals(15,db.queryForObject("SELECT credit FROM finance_entry WHERE source_type='MATERIAL_RECEIPT'",Integer.class));
        assertEquals("PRODUCTION",operations.resolveBarcode("PL-1").get("itemType"));
        assertEquals("MATERIAL",operations.resolveBarcode("ML-1").get("itemType"));
        assertEquals("FINISHED",operations.resolveBarcode("FB-"+batchId).get("itemType"));
        db.update("INSERT INTO wip_handoff(production_line_id,from_operation_id,to_operation_id,quantity,status) VALUES(1,1,2,1,'RECEIVED')");
        assertEquals("WIP",operations.resolveBarcode("WB-1").get("itemType"));
        for (int entry : new int[]{1,2}) for (int expected : new int[]{200,409}) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/finance/entries/"+entry+"/settle").header("Authorization","Bearer test-4").contentType("application/json").content("{\"reference\":\"TEST-001\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().is(expected));
        }
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM finance_entry WHERE settled_at IS NOT NULL",Integer.class));
        for (String report : new String[]{"sales","samples","materials","production","quality","wip","finished","payroll","margin","overdue","dormant"}) {
            byte[] bytes = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/reports/"+report+".xlsx").header("Authorization","Bearer test-4"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk()).andReturn().getResponse().getContentAsByteArray();
            try (var book = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
                assertNotNull(book.getSheetAt(0).getRow(0));
            }
        }
    }
}
