import com.group6.freshfruit.FreshFruitApplication;
import com.group6.freshfruit.dto.CompleteDeliveryRequest;
import com.group6.freshfruit.dto.StockOutRequest;
import com.group6.freshfruit.repository.OrderRepository;
import com.group6.freshfruit.service.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Import thủ công: không tự chạy cùng ứng dụng, không sửa schema, một transaction cho cả bộ. */
class DuLieuDemo {
    static final String MARKER = "demo_dataset_20261214_v1";
    static final String PREFIX = "DEMO261214";
    final ConfigurableApplicationContext ctx;
    final JdbcClient db;
    final Map<String, Long> added = new TreeMap<>();
    final LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    long shop, owner, staff, driver, farmOwner, fieldStaff, customer, zone, slot;
    List<Map<String, Object>> variants;
    final Map<Long, Long> lots = new HashMap<>();
    final List<Long> customers = new ArrayList<>(), vouchers = new ArrayList<>(), combos = new ArrayList<>();
    final List<Long> delivered = new ArrayList<>(), completed = new ArrayList<>();

    DuLieuDemo(ConfigurableApplicationContext ctx) { this.ctx = ctx; db = ctx.getBean(JdbcClient.class); }
    long n(String sql, Object... args) { return db.sql(sql).params(args).query(Long.class).single(); }
    void exec(String sql, Object... args) { db.sql(sql).params(args).update(); }
    long insert(String table, String columns, Object... values) {
        var keys = new GeneratedKeyHolder();
        db.sql("INSERT INTO " + table + " (" + columns + ") VALUES (" + String.join(",", Collections.nCopies(values.length, "?")) + ")")
                .params(values).update(keys);
        added.merge(table, 1L, Long::sum);
        return keys.getKey().longValue();
    }
    void link(String table, String columns, Object... values) {
        db.sql("INSERT INTO " + table + " (" + columns + ") VALUES (" + String.join(",", Collections.nCopies(values.length, "?")) + ")")
                .params(values).update();
        added.merge(table, 1L, Long::sum);
    }
    long user(String email) { return n("SELECT id FROM users WHERE email=?", email); }
    static long id(Map<String, Object> row, String key) { return ((Number) row.get(key)).longValue(); }
    static BigDecimal dec(Map<String, Object> row, String key) { return new BigDecimal(row.get(key).toString()); }
    void progress(String message) { System.out.println("DEMO: " + message); }

    void run() {
        shop = n("SELECT id FROM shops WHERE is_active=1 ORDER BY id LIMIT 1 FOR UPDATE");
        if (n("SELECT COUNT(*) FROM app_settings WHERE shop_id=? AND setting_key=?", shop, MARKER) > 0) {
            progress("Bộ dữ liệu đã tồn tại; bỏ qua để không import trùng."); return;
        }
        if (n("SELECT COUNT(*) FROM orders WHERE order_no LIKE ?", PREFIX + "%") > 0)
            throw new IllegalStateException("Tiền tố DEMO đã tồn tại nhưng thiếu marker; cần kiểm tra trước khi chạy lại.");
        owner=user("shopowner@freshfruit.test"); staff=user("staff@freshfruit.test"); driver=user("giaohang@freshfruit.test");
        farmOwner=user("farmowner@freshfruit.test"); fieldStaff=user("fieldstaff@freshfruit.test"); customer=user("khach@freshfruit.test");
        variants=db.sql("""
            SELECT v.id, v.product_id, v.quantity*u.factor_to_kg AS kg, cp.price
            FROM product_variants v JOIN products p ON p.id=v.product_id
            JOIN weight_units u ON u.id=v.weight_unit_id JOIN v_current_prices cp ON cp.variant_id=v.id
            WHERE p.status_code='on_sale' AND v.status_code='on_sale' ORDER BY v.id
            """).query().listOfRows();
        if (variants.size()<10) throw new IllegalStateException("Cần ít nhất 10 SKU đang bán, có giá.");
        customers(); inventory(); promotions(); farm(); orders(); afterSales(); cartsAndNotifications();
        validate();
        insert("app_settings", "shop_id,setting_key,value_text,data_type_code,description", shop, MARKER,
                "Imported " + today, "text", "DEMO: bộ dữ liệu tính năng nhập thủ công, không chạy lại");
        progress("Số bản ghi thêm trực tiếp theo bảng: " + added);
        progress("Tổng thêm trực tiếp: " + added.values().stream().mapToLong(Long::longValue).sum() + " (chưa tính lịch sử/phiếu do service và trigger tạo)");
    }

    void customers() {
        progress("Tạo khách hàng và địa chỉ");
        long root=insert("delivery_zones", "shop_id,name,ship_fee,free_ship_threshold,uses_time_slots,lead_time_days",
                shop,"DEMO Hà Nội",25000,300000,true,0);
        zone=insert("delivery_zones", "shop_id,parent_id,name,ship_fee,free_ship_threshold,uses_time_slots,lead_time_days",
                shop,root,"DEMO Cầu Giấy",25000,300000,true,0);
        insert("delivery_zones", "shop_id,parent_id,name,ship_fee,free_ship_threshold,uses_time_slots,lead_time_days",
                shop,root,"DEMO Đống Đa",30000,400000,false,1);
        slot=n("SELECT id FROM delivery_slots WHERE shop_id=? AND is_active=1 ORDER BY id LIMIT 1",shop);
        customers.add(customer);
        String hash=new BCryptPasswordEncoder(12).encode("FreshFruit@123");
        long role=n("SELECT id FROM roles WHERE code='customer'");
        String[] names={"Nguyễn Minh Anh","Trần Quốc Bảo","Lê Ngọc Linh","Phạm Hoàng Nam","Vũ Thu Hà","Đỗ Hải Đăng","Bùi Khánh Vy","Hoàng Gia Huy","Đặng Phương Thảo","Ngô Đức Minh"};
        for(int i=1;i<=10;i++) {
            long u=insert("users","full_name,email,phone,password_hash,status_code,email_verified_at",
                    "DEMO "+names[i-1],"demo"+i+"@freshfruit.test",String.format("091880%04d",i),hash,"active",new java.sql.Timestamp(System.currentTimeMillis()));
            link("user_roles","user_id,role_id",u,role); customers.add(u);
        }
        for(long u:customers) {
            insert("addresses","user_id,recipient_name,phone,address_line,zone_id,is_default",u,"Khách DEMO","0918800001","DEMO - 25 đường Cầu Giấy, Hà Nội",zone,
                    n("SELECT COUNT(*) FROM addresses WHERE user_id=? AND is_default=1",u)==0);
            ctx.getBean(RewardPointService.class).dieuChinhDiem(u,150);
        }
    }

    void inventory() {
        progress("Nhập lô và đóng gói cho toàn bộ SKU hiện có");
        long[] suppliers=new long[3];
        for(int i=0;i<3;i++) suppliers[i]=insert("suppliers","shop_id,name,phone,address",shop,
                "DEMO HTX trái cây "+List.of("Sơn La","Đà Lạt","Bắc Giang").get(i),"098770000"+i,"DEMO - vùng nguyên liệu VietGAP");
        for(int i=0;i<variants.size();i++) {
            var v=variants.get(i); long vid=id(v,"id"), pid=id(v,"product_id"); BigDecimal kg=dec(v,"kg");
            BigDecimal cost=dec(v,"price").divide(kg,2,RoundingMode.HALF_UP).multiply(new BigDecimal("0.35")).setScale(0,RoundingMode.DOWN);
            var expiry=today.plusDays(20);
            long receipt=insert("purchase_receipts","shop_id,supplier_id,receipt_no,receipt_date,created_by,note",shop,suppliers[i%3],PREFIX+"-PN"+i,today,owner,"DEMO phiếu nhập hàng");
            long line=insert("purchase_receipt_lines","receipt_id,product_id,quantity_kg,unit_price_per_kg,harvested_on,expires_on,passed_kg,failed_kg,checked_by,checked_at",
                    receipt,pid,kg.multiply(BigDecimal.valueOf(200)),cost,today.minusDays(1),expiry,kg.multiply(BigDecimal.valueOf(200)),0,staff,new java.sql.Timestamp(System.currentTimeMillis()));
            long lot=insert("lots","shop_id,lot_code,source_code,purchase_line_id,product_id,harvested_on,expires_on,accepted_kg,unit_cost_per_kg,status_code,qr_code,is_public_trace",
                    shop,PREFIX+"-LO"+i,"purchased",line,pid,today.minusDays(1),expiry,kg.multiply(BigDecimal.valueOf(200)),cost,"passed",PREFIX+"-QR"+i,true);
            lots.put(vid,lot);
            long doc=insert("stock_documents","shop_id,doc_no,doc_type_code,reason,created_by",shop,PREFIX+"-DG"+i,"packing","DEMO đóng gói nhập tồn",staff);
            insert("stock_document_lines","document_id,lot_id,variant_id,quantity_delta,kg_delta,unit_cost_snapshot",doc,lot,vid,120,kg.multiply(BigDecimal.valueOf(120)),cost.multiply(kg));
            if(i==0) {
                long loss=insert("stock_documents","shop_id,doc_no,doc_type_code,reason,created_by",shop,PREFIX+"-HH","loss","DEMO hao hụt sơ chế",staff);
                insert("stock_document_lines","document_id,lot_id,quantity_delta,kg_delta,unit_cost_snapshot",loss,lot,0,new BigDecimal("-0.1"),cost);
            }
        }
        // Một phiếu chưa kiểm và một lô gần hết hạn phục vụ màn kiểm hàng/cảnh báo.
        var v=variants.get(0); long pid=id(v,"product_id");
        long receipt=insert("purchase_receipts","shop_id,supplier_id,receipt_no,receipt_date,created_by,note",shop,suppliers[0],PREFIX+"-QC",today,owner,"DEMO chờ kiểm hàng");
        insert("purchase_receipt_lines","receipt_id,product_id,quantity_kg,unit_price_per_kg,harvested_on,expires_on",receipt,pid,20,20000,today,today.plusDays(5));
        long r2=insert("purchase_receipts","shop_id,supplier_id,receipt_no,receipt_date,created_by,note",shop,suppliers[0],PREFIX+"-EXP",today,owner,"DEMO lô sắp hết hạn");
        long l2=insert("purchase_receipt_lines","receipt_id,product_id,quantity_kg,unit_price_per_kg,harvested_on,expires_on,passed_kg,failed_kg,checked_by,checked_at",r2,pid,10,20000,today.minusDays(3),today.plusDays(1),10,0,staff,new java.sql.Timestamp(System.currentTimeMillis()));
        long exp=insert("lots","shop_id,lot_code,source_code,purchase_line_id,product_id,harvested_on,expires_on,accepted_kg,unit_cost_per_kg,status_code,qr_code",shop,PREFIX+"-EXP","purchased",l2,pid,today.minusDays(3),today.plusDays(1),10,20000,"passed",PREFIX+"-EXP-QR");
        long d=insert("stock_documents","shop_id,doc_no,doc_type_code,reason,created_by",shop,PREFIX+"-EXP-PACK","packing","DEMO tồn thấp, sắp hết hạn",staff);
        insert("stock_document_lines","document_id,lot_id,variant_id,quantity_delta,kg_delta,unit_cost_snapshot",d,exp,id(v,"id"),3,dec(v,"kg").multiply(BigDecimal.valueOf(3)),dec(v,"kg").multiply(BigDecimal.valueOf(20000)));
    }

    void promotions() {
        progress("Tạo voucher, combo và chiến dịch");
        for(int i=0;i<8;i++) {
            String state= i<4?"active":List.of("scheduled","paused","ended","active").get(i-4);
            var start=java.sql.Timestamp.valueOf(today.plusDays(i==4?3:-3).atStartOfDay());
            var end=java.sql.Timestamp.valueOf(today.plusDays(i==6?-1:30).atStartOfDay());
            long v=insert("vouchers","shop_id,code,name,discount_type_code,discount_value,max_discount,min_order_value,total_quantity,starts_at,ends_at,status_code",
                    shop,PREFIX+"V"+i,"DEMO "+List.of("Chào thành viên","Cuối tuần xanh","Giảm đơn lớn","Khách thân thiết","Sắp mở","Tạm dừng","Đã kết thúc","Ưu đãi trái cây").get(i),
                    i%2==0?"percent":"fixed",i%2==0?10:20000,30000,100000,200,start,end,state);
            vouchers.add(v);
            if(i<4) for(long u:customers) link("customer_vouchers","user_id,voucher_id",u,v);
        }
        for(int i=0;i<4;i++) {
            long c=insert("combos","shop_id,name,description,price,status_code",shop,"DEMO Combo "+List.of("Bữa sáng","Gia đình","Văn phòng","Quà tặng").get(i),"DEMO combo hai loại trái cây theo mùa",250000+i*50000,i==3?"draft":"active");
            combos.add(c);
            for(int k=0;k<2;k++) link("combo_items","combo_id,variant_id,quantity",c,id(variants.get((i*2+k)%variants.size()),"id"),1);
        }
        for(int i=0;i<3;i++) {
            long c=insert("campaigns","shop_id,name,banner_url,description,starts_at,ends_at,status_code",shop,"DEMO Mùa trái cây "+(i+1),"/images/hero-fruit-basket.webp","DEMO chiến dịch giới thiệu trái cây",
                    java.sql.Timestamp.valueOf(today.minusDays(2).atStartOfDay()),java.sql.Timestamp.valueOf(today.plusDays(30).atStartOfDay()),i==0?"active":i==1?"draft":"ended");
            for(int k=0;k<4;k++) link("campaign_products","campaign_id,product_id,sort_order",c,id(variants.get(i*4+k),"product_id"),k);
        }
    }

    void farm() {
        progress("Tạo nhà kính, quy trình, mùa vụ và bàn giao thu hoạch");
        long plant=n("SELECT plant_type_id FROM products WHERE id=?",id(variants.get(0),"product_id"));
        long variety=insert("plant_varieties","plant_type_id,name,traits,expected_growth_days,suitable_conditions",plant,"DEMO Giống VietGAP","Trái ngọt, năng suất ổn định",90,"Nhà kính thông thoáng, tưới nhỏ giọt");
        long procedure=insert("cultivation_procedures","plant_type_id,name,version,standards_note,status_code",plant,"DEMO Quy trình VietGAP",1,"DEMO nhật ký canh tác an toàn","active");
        long[] stages=new long[3];
        for(int i=0;i<3;i++) stages[i]=insert("procedure_stages","procedure_id,seq,name,expected_days,watering_guide,fertilizing_guide,pest_guide,environment_guide",procedure,i+1,List.of("Ươm giống","Chăm sóc","Thu hoạch").get(i),30,"Tưới nhỏ giọt mỗi ngày","Bón hữu cơ theo hướng dẫn","Kiểm tra sâu bệnh hàng tuần","Duy trì thông gió");
        for(int i=0;i<6;i++) {
            long greenhouse=insert("greenhouses","shop_id,code,name,area_m2,description,status_code",shop,PREFIX+"NK"+i,"DEMO Nhà kính "+(i+1),500,"DEMO nhà kính canh tác","active");
            String state=List.of("planned","approved","growing","harvesting","completed","cancelled").get(i);
            boolean approved=i>0&&i<5;
            long cycle=insert("crop_cycles","shop_id,greenhouse_id,variety_id,procedure_id,area_m2,planned_plants,start_date,expected_harvest_date,status_code,occupies_greenhouse,approved_by,approved_at",
                    shop,greenhouse,variety,procedure,400,800,today.minusDays(90),today.plusDays(5),state,i>=1&&i<=3,approved?farmOwner:null,approved?java.sql.Timestamp.valueOf(today.minusDays(89).atStartOfDay()):null);
            if(i==0||i==5) continue;
            for(int k=0;k<3;k++) insert("farm_records","crop_cycle_id,record_type_code,stage_id,recorded_by,recorded_at,soil_moisture,note,photos",cycle,"log",stages[k],fieldStaff,java.sql.Timestamp.valueOf(today.minusDays(5-k).atTime(1,0)),65,"DEMO nhật ký "+List.of("tưới nước","bón phân hữu cơ","kiểm tra chất lượng").get(k),"[]");
            long incident=insert("farm_records","crop_cycle_id,record_type_code,recorded_by,recorded_at,incident_status_code,note,photos",cycle,"incident",fieldStaff,new java.sql.Timestamp(System.currentTimeMillis()),"handling","DEMO phát hiện sâu trên một số lá","[]");
            insert("farm_records","crop_cycle_id,record_type_code,parent_record_id,recorded_by,recorded_at,note,photos",cycle,"incident_action",incident,fieldStaff,new java.sql.Timestamp(System.currentTimeMillis()),"DEMO cách ly khu vực và xử lý sinh học","[]");
            long proposal=insert("harvest_proposals","crop_cycle_id,proposed_by,proposed_at,note,decision_code,decided_by,decided_at",cycle,fieldStaff,new java.sql.Timestamp(System.currentTimeMillis()),"DEMO đề xuất thu hoạch",i>=3?"approved":null,i>=3?farmOwner:null,i>=3?new java.sql.Timestamp(System.currentTimeMillis()):null);
            if(i>=3) {
                long lot=insert("lots","shop_id,lot_code,source_code,product_id,harvested_on,expires_on,accepted_kg,unit_cost_per_kg,status_code,qr_code,is_public_trace",shop,PREFIX+"-TH"+i,"harvested",id(variants.get(0),"product_id"),today,today.plusDays(10),50,i==3?null:20000,"passed",PREFIX+"-THQR"+i,i==4);
                long harvest=insert("harvests","crop_cycle_id,proposal_id,lot_id,harvested_on,quantity_kg,harvested_by,photos",cycle,proposal,lot,today,50,fieldStaff,"[]");
                insert("handovers","harvest_id,handed_kg,handed_by,handed_at,received_kg,received_by,received_at,condition_note",harvest,50,fieldStaff,new java.sql.Timestamp(System.currentTimeMillis()),i==4?50:null,i==4?staff:null,i==4?new java.sql.Timestamp(System.currentTimeMillis()):null,i==4?"DEMO đã nhận đủ, chất lượng tốt":null);
            }
        }
    }

    void orders() {
        var service=ctx.getBean(OrderService.class); var repo=ctx.getBean(OrderRepository.class);
        var export=ctx.getBean(StockOutService.class); var shipping=ctx.getBean(DeliveryService.class);
        for(int i=0;i<40;i++) {
            int kind=i<24?i%12:i<32?7:8;
            long u=i%3==0?customer:customers.get(1+i%10);
            String email=db.sql("SELECT email FROM users WHERE id=?").param(u).query(String.class).single();
            long order=insert("orders","shop_id,order_no,user_id,ship_to_name,ship_to_phone,ship_to_line,zone_id,slot_id,delivery_date,ship_fee_snapshot,status_code,status_reason,status_changed_by,payment_method_code,payment_status_code,payment_due_at,idempotency_key",
                    shop,PREFIX+"-DH"+String.format("%03d",i+1),u,"Khách DEMO","0918800001","DEMO - 25 Cầu Giấy, Hà Nội",zone,slot,today.plusDays(kind>=3&&kind<=8?0:1+i/10),25000,kind==11?"pending_payment":"pending_confirm","DEMO dữ liệu thử tính năng",u,kind==11?"online":"cod","unpaid",kind==11?java.sql.Timestamp.valueOf(today.plusDays(2).atStartOfDay()):null,PREFIX+"-KEY"+i);
            long reserve=insert("stock_documents","shop_id,doc_no,doc_type_code,order_id,reason,created_by",shop,PREFIX+"-GIU"+i,"reserve",order,"DEMO giữ hàng khi đặt đơn",u);
            for(int k=0;k<2;k++) {
                var v=variants.get((i*2+k)%variants.size()); long vid=id(v,"id");
                insert("order_items","order_id,variant_id,quantity,unit_price_snapshot,discount_snapshot,net_paid_snapshot",order,vid,2,dec(v,"price"),0,dec(v,"price").multiply(BigDecimal.valueOf(2)));
                insert("stock_document_lines","document_id,lot_id,variant_id,quantity_delta,kg_delta,unit_cost_snapshot,unit_price_snapshot",reserve,lots.get(vid),vid,2,0,dec(v,"price").multiply(new BigDecimal("0.35")),dec(v,"price"));
            }
            if(kind==9) service.cancel(order,"DEMO khách đổi kế hoạch",email);
            else if(kind==10) service.reject(order,"DEMO khách yêu cầu đổi địa chỉ ngoài vùng giao","shopowner@freshfruit.test");
            else if(kind==11) {
                insert("payment_transactions","order_id,gateway_code,gateway_txn_ref,amount,status_code,expires_at,payload",order,"vnpay",PREFIX+"-PAY"+i,repo.netPaidTotal(order).add(BigDecimal.valueOf(25000)),i<12?"created":"failed",java.sql.Timestamp.valueOf(today.plusDays(2).atStartOfDay()),"{\"demo\":true,\"note\":\"Fixture only; no gateway request\"}");
            } else if(kind>0) {
                service.approve(order,"shopowner@freshfruit.test");
                if(kind==2) repo.changeStatus(order,"confirmed","picking","DEMO đang nhặt hàng",staff);
                else if(kind>=3) {
                    var pick=db.sql("SELECT DISTINCT lt.id,lt.qr_code FROM stock_document_lines l JOIN stock_documents d ON d.id=l.document_id JOIN lots lt ON lt.id=l.lot_id WHERE d.order_id=? AND d.doc_type_code='reserve'").param(order)
                            .query((r,n)->new StockOutRequest.Quet(r.getLong(1),r.getString(2))).list();
                    long shipment=export.export(order,new StockOutRequest(pick),"staff@freshfruit.test");
                    if(kind>=4) shipping.assign(shipment,driver);
                    if(kind>=5) {
                        var assigned = (Map<?, ?>) shipping.detailForShop(shipment).get("van_don");
                        shipping.handOver(shipment, driver, java.time.Instant.parse((String) assigned.get("phan_cong_luc")));
                        shipping.start(shipment,"giaohang@freshfruit.test");
                    }
                    if(kind==6) shipping.finish(shipment,new CompleteDeliveryRequest("failed","customer_absent",List.of(),"DEMO khách hẹn giao lại",null),"giaohang@freshfruit.test");
                    if(kind==7||kind==8) {
                        var codTotal = (BigDecimal) ((Map<?, ?>) shipping.detailForStaff(shipment,"giaohang@freshfruit.test").get("van_don")).get("tong_tien");
                        shipping.finish(shipment,new CompleteDeliveryRequest("success",null,List.of("/images/hero-fruit-basket.webp"),"DEMO bằng chứng minh họa, không phải giao dịch thật",codTotal),"giaohang@freshfruit.test");
                        delivered.add(order);
                        if(kind==8) { service.confirmReceived(order,email); completed.add(order); }
                    }
                }
            }
            progress("Đơn " +(i+1)+"/40 đã tạo, tình huống "+kind);
        }
    }

    void afterSales() {
        progress("Tạo khiếu nại, bồi thường và đánh giá");
        String[] states={"submitted","reviewing","awaiting_customer","compensating","resolved","rejected","withdrawn"};
        for(int i=0;i<7;i++) {
            long order=delivered.get(i), u=n("SELECT user_id FROM orders WHERE id=?",order);
            long c=insert("complaints","order_id,user_id,reason_code,description,status_code,photos",order,u,i%2==0?"damaged":"missing","DEMO khiếu nại kiểm tra luồng "+states[i],"submitted","[\"/images/hero-fruit-basket.webp\"]");
            insert("complaint_items","complaint_id,order_item_id,quantity",c,n("SELECT MIN(id) FROM order_items WHERE order_id=?",order),1);
            insert("complaint_events","complaint_id,actor_id,event_type_code,note,photos",c,u,"submitted","DEMO khách gửi yêu cầu","[]");
            if(i==0) continue;
            exec("UPDATE complaints SET status_code='reviewing' WHERE id=?",c);
            insert("complaint_events","complaint_id,actor_id,event_type_code,note,photos",c,owner,"response","DEMO shop tiếp nhận kiểm tra","[]");
            if(i==2) exec("UPDATE complaints SET status_code='awaiting_customer' WHERE id=?",c);
            if(i==3||i==4) {
                exec("UPDATE complaints SET status_code='compensating',resolution_type_code='refund',refund_amount=10000,resolution_note='DEMO hoàn tiền ngoài hệ thống' WHERE id=?",c);
                if(i==4) {
                    exec("UPDATE complaints SET status_code='resolved',resolved_by=?,resolved_at=NOW(3),compensated_at=NOW(3),compensation_proof_url='/images/hero-fruit-basket.webp' WHERE id=?",owner,c);
                    insert("complaint_events","complaint_id,actor_id,event_type_code,note,photos",c,owner,"resolved","DEMO đã xác nhận bồi thường minh họa","[]");
                }
            }
            if(i==5) exec("UPDATE complaints SET status_code='rejected',resolution_note='DEMO bằng chứng không khớp sản phẩm',resolved_by=?,resolved_at=NOW(3) WHERE id=?",owner,c);
            if(i==6) exec("UPDATE complaints SET status_code='withdrawn' WHERE id=?",c);
        }
        for(int i=0;i<completed.size();i++) {
            long order=completed.get(i),u=n("SELECT user_id FROM orders WHERE id=?",order);
            long review=insert("reviews","order_item_id,author_id,rating,content,photos",n("SELECT MIN(id) FROM order_items WHERE order_id=?",order),u,3+i%3,"DEMO trái cây tươi, đóng gói cẩn thận. Đánh giá mẫu "+(i+1),"[]");
            if(i<4) insert("reviews","parent_review_id,author_id,content,photos",review,owner,"DEMO FreshFruit cảm ơn bạn đã mua hàng!","[]");
            if(i==completed.size()-1) exec("UPDATE reviews SET is_hidden=1,moderated_by=?,moderation_reason='DEMO đánh giá ẩn để xem màn kiểm duyệt' WHERE id=?",user("admin@freshfruit.test"),review);
        }
    }

    void cartsAndNotifications() {
        progress("Tạo giỏ hàng mẫu và thông báo");
        for(int i=1;i<customers.size();i++) {
            long u=customers.get(i);
            long cart=insert("carts","user_id,expires_at",u,java.sql.Timestamp.valueOf(today.plusDays(30).atStartOfDay()));
            for(int k=0;k<2;k++) {
                var v=variants.get((i+k)%variants.size());
                insert("cart_items","cart_id,variant_id,quantity,unit_price_when_added",cart,id(v,"id"),1+k,dec(v,"price"));
            }
            if(i<4) insert("cart_items","cart_id,combo_id,quantity,unit_price_when_added",cart,combos.get(i-1),1,250000+(i-1)*50000);
        }
        var recipients=new ArrayList<>(customers); recipients.addAll(List.of(owner,staff,driver,farmOwner,fieldStaff));
        for(long u:recipients) for(String type:List.of("system","promotion")) insert("notifications","user_id,type_code,title,body,payload",u,type,"DEMO "+(type.equals("system")?"Dữ liệu thử tính năng đã sẵn sàng":"Ưu đãi trái cây mỗi ngày"),"DEMO - dữ liệu minh họa cho nhóm SWP, không phải giao dịch thật","{\"demo\":true}");
    }

    void validate() {
        if(added.values().stream().mapToLong(Long::longValue).sum()<100) throw new IllegalStateException("Chưa đủ 100 bản ghi");
        if(n("SELECT COUNT(*) FROM orders WHERE order_no LIKE ?",PREFIX+"%")!=40) throw new IllegalStateException("Sai số đơn demo");
        if(n("SELECT COUNT(*) FROM v_stock_by_lot_variant s JOIN lots l ON l.id=s.lot_id WHERE l.lot_code LIKE ? AND (s.on_hand<0 OR s.reserved<0 OR s.available<0)",PREFIX+"%")!=0) throw new IllegalStateException("Tồn kho không hợp lệ");
        if(n("SELECT COUNT(*) FROM order_items oi JOIN orders o ON o.id=oi.order_id WHERE o.order_no LIKE ? AND oi.net_paid_snapshot<>oi.quantity*oi.unit_price_snapshot-oi.discount_snapshot",PREFIX+"%")!=0) throw new IllegalStateException("Sai snapshot tiền hàng");
        if(n("SELECT COUNT(*) FROM complaints WHERE description LIKE 'DEMO khiếu nại%'")!=7) throw new IllegalStateException("Sai số khiếu nại");
        progress("Kiểm tra số lượng, snapshot tiền và tồn kho hợp lệ.");
    }

    void promotionOrders() {
        shop=n("SELECT id FROM shops ORDER BY id LIMIT 1 FOR UPDATE");
        String marker=MARKER+"_promotions";
        if(n("SELECT COUNT(*) FROM app_settings WHERE shop_id=? AND setting_key=?",shop,marker)>0) {
            progress("Đơn khuyến mãi đã tồn tại; bỏ qua."); return;
        }
        if(n("SELECT COUNT(*) FROM app_settings WHERE shop_id=? AND setting_key=?",shop,MARKER)==0)
            throw new IllegalStateException("Phải nhập bộ dữ liệu chính trước");
        customer=user("khach@freshfruit.test"); owner=user("shopowner@freshfruit.test");
        zone=n("SELECT id FROM delivery_zones WHERE name='DEMO Cầu Giấy' AND shop_id=?",shop);
        slot=n("SELECT id FROM delivery_slots WHERE shop_id=? AND is_active=1 ORDER BY id LIMIT 1",shop);
        var repo=ctx.getBean(OrderRepository.class);
        long voucher=n("SELECT id FROM vouchers WHERE code=?",PREFIX+"V1");
        long combo=n("SELECT id FROM combos WHERE name='DEMO Combo Bữa sáng' AND shop_id=?",shop);
        var v=db.sql("SELECT v.id,cp.price FROM product_variants v JOIN v_current_prices cp ON cp.variant_id=v.id ORDER BY v.id LIMIT 1").query().singleRow();
        for(int i=0;i<3;i++) {
            int points=i==2?0:5;
            long order=insert("orders","shop_id,order_no,user_id,ship_to_name,ship_to_phone,ship_to_line,zone_id,slot_id,delivery_date,ship_fee_snapshot,voucher_id,voucher_discount,points_used,points_discount,status_code,status_reason,status_changed_by,payment_method_code,payment_status_code,idempotency_key",
                    shop,PREFIX+"-PROMO"+i,customer,"Khách DEMO","0918800001","DEMO - 25 Cầu Giấy, Hà Nội",zone,slot,today.plusDays(2),25000,i==0?voucher:null,i==0?20000:0,points,points*1000,"pending_confirm","DEMO voucher/điểm/combo",customer,"cod","unpaid",PREFIX+"-PROMOKEY"+i);
            if(i==0||i==2) repo.insertComboItem(order,combo,1,BigDecimal.valueOf(250000),BigDecimal.valueOf(i==0?25000:0));
            else repo.insertItem(order,id(v,"id"),2,dec(v,"price"),BigDecimal.valueOf(5000));
            ctx.getBean(RewardPointService.class).truDiemKhiDat(customer,order,points);
            long doc=insert("stock_documents","shop_id,doc_no,doc_type_code,order_id,created_by",shop,PREFIX+"-PROMOGIU"+i,"reserve",order,customer);
            List<Map<String,Object>> components=i==1?List.of(Map.of("variant_id",id(v,"id"),"quantity",2)):
                    db.sql("SELECT variant_id,quantity FROM combo_items WHERE combo_id=? ORDER BY variant_id").param(combo).query().listOfRows();
            for(var component:components) {
                long vid=id(component,"variant_id");
                long lot=n("SELECT l.id FROM lots l JOIN product_variants v ON v.product_id=l.product_id WHERE v.id=? AND l.lot_code LIKE ? ORDER BY l.id LIMIT 1",vid,PREFIX+"-LO%");
                repo.insertDocLine(doc,lot,vid,(int)id(component,"quantity"),order);
            }
            if(i==1) ctx.getBean(OrderService.class).cancel(order,"DEMO hủy đơn và hoàn điểm","khach@freshfruit.test");
        }
        long o=n("SELECT o.id FROM orders o WHERE o.order_no LIKE ? AND o.status_code IN ('delivered','completed') AND NOT EXISTS(SELECT 1 FROM complaints c WHERE c.order_id=o.id) ORDER BY o.id LIMIT 1",PREFIX+"%");
        long u=n("SELECT user_id FROM orders WHERE id=?",o);
        long privateVoucher=insert("vouchers","shop_id,code,name,discount_type_code,discount_value,min_order_value,total_quantity,recipient_user_id,starts_at,ends_at,status_code",shop,PREFIX+"COMP","DEMO Voucher bồi thường","fixed",20000,0,1,u,java.sql.Timestamp.valueOf(today.atStartOfDay()),java.sql.Timestamp.valueOf(today.plusDays(30).atStartOfDay()),"active");
        link("customer_vouchers","user_id,voucher_id",u,privateVoucher);
        long c=insert("complaints","order_id,user_id,reason_code,description,status_code,photos",o,u,"other","DEMO khiếu nại bồi thường voucher","submitted","[]");
        insert("complaint_items","complaint_id,order_item_id,quantity",c,n("SELECT MIN(id) FROM order_items WHERE order_id=?",o),1);
        insert("complaint_events","complaint_id,actor_id,event_type_code,note,photos",c,u,"submitted","DEMO yêu cầu hỗ trợ","[]");
        exec("UPDATE complaints SET status_code='compensating',resolution_type_code='compensation_voucher',compensation_voucher_id=?,resolution_note='DEMO cấp voucher bồi thường 20.000 đồng' WHERE id=?",privateVoucher,c);
        exec("UPDATE complaints SET status_code='resolved',resolved_by=?,resolved_at=NOW(3),compensated_at=NOW(3) WHERE id=?",owner,c);
        insert("complaint_events","complaint_id,actor_id,event_type_code,note,photos",c,owner,"compensation","DEMO đã cấp voucher bồi thường","[]");
        if(n("SELECT COUNT(*) FROM orders WHERE order_no LIKE ?",PREFIX+"-PROMO%")!=3)
            throw new IllegalStateException("Sai số đơn khuyến mãi");
        insert("app_settings","shop_id,setting_key,value_text,data_type_code,description",shop,marker,"Imported "+today,"text","DEMO bổ sung đơn combo, voucher, tiêu/hoàn điểm và bồi thường");
        progress("Đã tạo 3 đơn khuyến mãi và 1 khiếu nại bồi thường voucher; kiểm tra hợp lệ.");
    }

    public static void main(String[] args) {
        if(args.length!=1||!List.of("--import-demo","--import-promotions").contains(args[0])) throw new IllegalArgumentException("Cần --import-demo hoặc --import-promotions");
        try(var ctx=new SpringApplicationBuilder(FreshFruitApplication.class).run("--server.port=0","--spring.devtools.restart.enabled=false","--logging.level.root=ERROR")) {
            new TransactionTemplate(ctx.getBean(PlatformTransactionManager.class)).executeWithoutResult(status -> {
                var seed=new DuLieuDemo(ctx);
                if(args[0].equals("--import-demo")) seed.run(); else seed.promotionOrders();
            });
            System.out.println("DEMO: COMMIT thành công.");
        }
    }
}
