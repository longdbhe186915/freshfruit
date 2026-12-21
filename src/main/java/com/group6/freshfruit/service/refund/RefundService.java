package com.group6.freshfruit.service.refund;
import com.group6.freshfruit.config.ApiException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.dto.refund.ApproveRefundRequest;
import com.group6.freshfruit.dto.refund.ConfirmRefundRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.refund.RefundRepository;
import com.group6.freshfruit.service.notification.NotificationService;
import com.group6.freshfruit.service.reward.RewardPointService;
@Service @Transactional
public class RefundService {
    private final RefundRepository repo;private final UserRepository users;private final NotificationService notices;private final RewardPointService points;
    RefundService(RefundRepository repo,UserRepository users,NotificationService notices,RewardPointService points){this.repo=repo;this.users=users;this.notices=notices;this.points=points;}
    static BigDecimal money(Object value){return value instanceof BigDecimal b?b:new BigDecimal(value.toString());}
    static long id(Object value){return ((Number)value).longValue();}
    private long actor(String email){return users.userId(email).orElseThrow(()->ApiException.notFound("Không có tài khoản."));}
    private Map<String,Object> order(long id){return repo.order(id).orElseThrow(()->ApiException.notFound("Không có đơn."));}
    private BigDecimal paid(Map<String,Object> order){
        var total=money(order.get("tong_tien"));
        if(!"paid".equals(order.get("payment_status_code")) || total.signum()<=0 || money(order.get("da_thu")).compareTo(total)<0)throw ApiException.conflict(null,"Đơn chưa được xác nhận thu đủ tiền hoặc đã hoàn tiền.");
        return total;
    }
    private boolean undelivered(Map<String,Object> o){return List.of("cancelled","rejected").contains(o.get("status_code")) || "returned".equals(o.get("van_don"));}
    private boolean openComplaint(Map<String,Object> c){return c.get("compensated_at")==null && List.of("submitted","reviewing","awaiting_customer","compensating").contains(c.get("status_code")) && (c.get("resolution_type_code")==null || "refund".equals(c.get("resolution_type_code")));}
    private BigDecimal goodsCap(Map<String,Object> c,BigDecimal total){return money(c.get("muc_hoan")).min(total);}
    private BigDecimal complaintCap(Map<String,Object> c,Map<String,Object> o,BigDecimal total){
        var goods=goodsCap(c,total);
        boolean all=Boolean.TRUE.equals(c.get("toan_bo_hang")) || (c.get("toan_bo_hang") instanceof Number n && n.intValue()==1);
        boolean shopFault=Set.of("damaged","spoiled","wrong_item","missing").contains(Objects.toString(c.get("reason_code"),""));
        return all && shopFault ? goods.add(money(o.getOrDefault("phi_ship",BigDecimal.ZERO))).min(total) : goods;
    }
    private void checkComplaintAmount(BigDecimal amount,Map<String,Object> c,Map<String,Object> o,BigDecimal total){
        var goods=goodsCap(c,total);var cap=complaintCap(c,o,total);
        if(amount==null || amount.signum()<=0 || amount.scale()>2 || amount.compareTo(cap)>0
                || (amount.compareTo(goods)>0 && amount.compareTo(total)!=0))
            throw ApiException.invalid("so_tien","Số hoàn không vượt tiền hàng; chỉ hoàn phí ship khi hoàn toàn bộ đơn đủ điều kiện.");
    }
    @Transactional(readOnly=true) public List<Map<String,Object>> list(){return repo.list();}
    @Transactional(readOnly=true) public List<Map<String,Object>> eligible(){
        var result=new ArrayList<Map<String,Object>>();
        for(var o:repo.candidates()){
            try{paid(o);}catch(ApiException e){continue;}
            long order=id(o.get("order_id"));
            if(undelivered(o) && !repo.compensated(order,null))result.add(candidate(o,null,money(o.get("tong_tien")),"Hoàn toàn bộ đơn không giao được"));
            else if(List.of("delivered","completed").contains(o.get("status_code")))for(var c:repo.complaints(order)){
                var total=money(o.get("tong_tien"));var cap=complaintCap(c,o,total);
                if(openComplaint(c) && !repo.compensated(order,id(c.get("id"))) && id(c.get("user_id"))==id(o.get("user_id")) && cap.signum()>0){
                    var option=candidate(o,id(c.get("id")),cap,"Khiếu nại #"+c.get("id"));
                    option.put("tien_hang",goodsCap(c,total));option.put("phi_ship_hoan",cap.subtract(goodsCap(c,total)));
                    result.add(option);
                }
            }
        }return result;
    }
    private Map<String,Object> candidate(Map<String,Object> o,Long complaint,BigDecimal cap,String label){var m=new LinkedHashMap<String,Object>();m.put("don_id",o.get("order_id"));m.put("ma_don",o.get("ma_don"));m.put("khieu_nai_id",complaint);m.put("muc_hoan",cap);m.put("loai",label);return m;}
    public long approve(ApproveRefundRequest form,String email){
        if(form==null || form.don_id()==null || form.ly_do()==null || form.ly_do().isBlank() || form.ly_do().length()>500)throw ApiException.invalid(null,"Nhập đơn và lý do hợp lệ.");
        repo.lockOrder(form.don_id());var o=order(form.don_id());var amount=paid(o);var total=amount;
        if(repo.forOrder(form.don_id()).isPresent() || repo.compensated(form.don_id(),form.khieu_nai_id()))throw ApiException.conflict(null,"Đơn đã có phiếu hoàn hoặc bồi thường khác.");
        if(form.khieu_nai_id()==null){
            if(!undelivered(o))throw ApiException.conflict(null,"Cần kho xác nhận nhận hoàn, hoặc đơn đã hủy/từ chối.");
            if(form.so_tien()!=null && form.so_tien().compareTo(amount)!=0)throw ApiException.invalid("so_tien","Đơn không giao được hoàn toàn bộ tiền thực thu.");
        }else{
            repo.lockComplaint(form.khieu_nai_id()).orElseThrow(()->ApiException.notFound("Không có khiếu nại."));
            var c=repo.complaints(form.don_id()).stream().filter(x->id(x.get("id"))==form.khieu_nai_id()).findFirst().orElseThrow(()->ApiException.notFound("Khiếu nại không thuộc đơn."));
            if(!List.of("delivered","completed").contains(o.get("status_code")) || !openComplaint(c) || id(c.get("user_id"))!=id(o.get("user_id")))throw ApiException.conflict(null,"Khiếu nại không đủ điều kiện hoàn tiền.");
            amount=form.so_tien();checkComplaintAmount(amount,c,o,total);
            if(repo.approveComplaint(form.khieu_nai_id(),amount.min(goodsCap(c,total)),form.ly_do().trim())!=1)throw ApiException.conflict(null,"Khiếu nại đã thay đổi.");
        }
        long result=repo.insert(form.don_id(),form.khieu_nai_id(),amount,form.ly_do().trim(),actor(email));
        if(form.khieu_nai_id()!=null)repo.complaintEvent(form.khieu_nai_id(),actor(email),"response","Shop duyệt hoàn "+amount.toPlainString()+" đ, đang chờ chuyển khoản.");
        notices.gui(id(o.get("user_id")),"order_status","Đã duyệt hoàn tiền đơn "+o.get("ma_don"),"Cửa hàng đã duyệt hoàn "+amount.toPlainString()+" đ. Đang chờ chuyển khoản.","{\"order_id\":"+form.don_id()+"}");return result;
    }
    public static boolean validProof(String value){
        if(value==null || value.length()>500)return false;
        if(value.matches("/uploads/[a-fA-F0-9-]{36}\\.(jpg|png|webp)"))return Files.isRegularFile(Path.of(value.substring(1)));
        try{var u=URI.create(value);return "https".equals(u.getScheme()) && u.getHost()!=null && u.getUserInfo()==null;}catch(IllegalArgumentException e){return false;}
    }
    public void complete(long id,ConfirmRefundRequest form,String email){
        if(form==null || form.ma_giao_dich()==null || form.ma_giao_dich().isBlank() || form.ma_giao_dich().length()>100 || !validProof(form.bang_chung()))throw ApiException.invalid(null,"Nhập mã chuyển khoản và bằng chứng HTTPS/ảnh đã tải lên.");
        var seen=repo.find(id).orElseThrow(()->ApiException.notFound("Không có phiếu hoàn."));long order=id(seen.get("order_id"));
        repo.lockOrder(order);var refund=repo.find(id).orElseThrow();var o=order(order);var total=paid(o);var amount=money(refund.get("amount"));
        Long complaint=refund.get("complaint_id")==null?null:id(refund.get("complaint_id"));
        if(!"approved".equals(refund.get("status_code")) || amount.compareTo(total)>0 || repo.compensated(order,complaint))throw ApiException.conflict(null,"Phiếu đã hoàn hoặc đơn có bồi thường khác.");
        long actor=actor(email);
        BigDecimal goodsAmount=amount;
        if(complaint!=null){
            var c=repo.complaints(order).stream().filter(x->id(x.get("id"))==complaint).findFirst().orElseThrow(()->ApiException.notFound("Không có khiếu nại."));
            checkComplaintAmount(amount,c,o,total);goodsAmount=amount.min(goodsCap(c,total));
        }
        if(complaint!=null && repo.resolveComplaint(complaint,goodsAmount,form.bang_chung(),actor)!=1)throw ApiException.conflict(null,"Khiếu nại đã thay đổi, chưa thể xác nhận hoàn.");
        if(repo.complete(id,form.ma_giao_dich().trim(),form.bang_chung(),actor)!=1)throw ApiException.conflict(null,"Phiếu đã được xử lý.");
        if(amount.compareTo(total)==0 && repo.markRefunded(order)!=1)throw ApiException.conflict(null,"Trạng thái thanh toán đã đổi.");
        if(complaint!=null)repo.complaintEvent(complaint,actor,"compensation","Shop xác nhận đã chuyển khoản "+amount.toPlainString()+" đ. Mã giao dịch: "+form.ma_giao_dich().trim());
        points.thuHoiDiemKhiHoanTat(order);
        notices.gui(id(o.get("user_id")),"order_status","Đã hoàn tiền đơn "+o.get("ma_don"),"Cửa hàng xác nhận đã chuyển khoản "+amount.toPlainString()+" đ. Mã giao dịch: "+form.ma_giao_dich().trim(),"{\"order_id\":"+order+"}");
    }
    @Transactional(readOnly=true) public Map<String,Object> forCustomer(long order,String email){var o=order(order);if(id(o.get("user_id"))!=actor(email))throw ApiException.notFound("Không có đơn.");return repo.forOrder(order).orElseGet(Map::of);}
}
