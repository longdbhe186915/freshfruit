package com.group6.freshfruit.service.inventory;
import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.inventory.ReceiveReturnRequest;
import com.group6.freshfruit.repository.inventory.ReturnToStockRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import com.group6.freshfruit.service.notification.NotificationService;
import com.group6.freshfruit.service.order.OrderService;
import com.group6.freshfruit.service.reward.RewardPointService;

@Service @Transactional
public class ReturnToStockService {
    private final ReturnToStockRepository repo; private final InventoryService kho; private final OrderService orders;
    private final RewardPointService points; private final UserRepository users; private final ObjectMapper json;private final NotificationService notices;
    ReturnToStockService(ReturnToStockRepository repo,InventoryService kho,OrderService orders,RewardPointService points,UserRepository users,ObjectMapper json,NotificationService notices){this.repo=repo;this.kho=kho;this.orders=orders;this.points=points;this.users=users;this.json=json;this.notices=notices;}
    @Transactional(readOnly=true)
    public Map<String,Object> detail(long id){long order=order(id);return Map.of("dong",repo.lines(order),"bien_ban",repo.receipt(id).orElseGet(Map::of));}
    private long order(long id){return repo.orderId(id).orElseThrow(()->ApiException.notFound("Không có vận đơn."));}
    public void receive(long id,ReceiveReturnRequest form,String email){
        if(form==null || form.dong()==null || form.dong().isEmpty() || form.ghi_chu()==null || form.ghi_chu().isBlank() || form.ghi_chu().length()>500) throw ApiException.invalid(null,"Nhập đầy đủ biên bản nhận hoàn.");
        long order=order(id); repo.lockOrder(order); var shipment=repo.lockShipment(id);
        if(!"returning".equals(shipment.get("status_code")) || repo.hasReturn(order) || repo.receipt(id).isPresent()) throw ApiException.conflict(null,"Vận đơn không chờ nhận hoàn hoặc đã có phiếu hoàn.");
        var issued=repo.lines(order); if(issued.isEmpty() || issued.size()!=form.dong().size()) throw ApiException.invalid("dong","Cần xác nhận đủ các dòng đã xuất.");
        var byKey=new HashMap<String,ReceiveReturnRequest.Dong>();
        for(var d:form.dong()) {
            if(d==null || d.lo_id()==null || d.sku_id()==null || d.thuc_nhan()==null || d.dat()==null || d.dat().signum()<0 || d.thuc_nhan().compareTo(d.dat())<0
                || d.thuc_nhan().stripTrailingZeros().scale()>0 || d.dat().stripTrailingZeros().scale()>0 || d.thuc_nhan().compareTo(new BigDecimal("999999999"))>0
                || byKey.put(d.lo_id()+":"+d.sku_id(),d)!=null) throw ApiException.invalid("dong","Dòng nhận hoàn không hợp lệ hoặc bị trùng.");
        }
        var audit=new ArrayList<Map<String,Object>>();var accepted=new ArrayList<InventoryService.DongNhanHoan>();
        for(var row:issued){
            long lot=((Number)row.get("lo_id")).longValue(),sku=((Number)row.get("sku_id")).longValue(),qty=((Number)row.get("da_xuat")).longValue();
            var d=byKey.get(lot+":"+sku); if(d==null || d.thuc_nhan().compareTo(BigDecimal.valueOf(qty))>0)throw ApiException.invalid("dong","Hàng nhận không thuộc đơn hoặc vượt lượng đã xuất.");
            int actual=d.thuc_nhan().intValueExact(),good=d.dat().intValueExact();
            var locked=repo.lockLot(lot);
            if(good>0){
                if(!List.of("passed","depleted").contains(locked.get("status_code")) || LocalDate.parse(locked.get("han_dung").toString()).isBefore(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")))) throw ApiException.invalid("dat","Lô khóa/chưa đạt/hết hạn không được nhập lại hàng đạt.");
                accepted.add(new InventoryService.DongNhanHoan(lot,sku,good,(BigDecimal)row.get("gia_von")));
            }
            audit.add(Map.of("lo_id",lot,"sku_id",sku,"sku",row.get("sku"),"ma_lo",row.get("ma_lo"),"da_xuat",qty,"thuc_nhan",actual,"dat",good,"hong",actual-good,"thieu",qty-actual));
        }
        Long doc=kho.nhanHoan(order,accepted,form.ghi_chu().trim(),email);
        long actor=users.userId(email).orElseThrow(()->ApiException.notFound("Không có tài khoản."));
        repo.save(id,actor,form.ghi_chu().trim(),json.writeValueAsString(audit),doc);
        if(repo.complete(id)!=1)throw ApiException.conflict(null,"Vận đơn đã đổi trạng thái.");
        orders.markReturned(order,"Kho nhận hàng hoàn: "+form.ghi_chu().trim(),email);
        points.thuHoiDiemKhiHoanTat(order);
        if(shipment.get("delivery_staff_id")!=null)notices.gui(((Number)shipment.get("delivery_staff_id")).longValue(),"order_status","Kho đã nhận hàng hoàn","Kho đã kiểm nhận và lưu biên bản hàng hoàn.","{\"order_id\":"+order+",\"shipment_id\":"+id+"}");
    }
}
