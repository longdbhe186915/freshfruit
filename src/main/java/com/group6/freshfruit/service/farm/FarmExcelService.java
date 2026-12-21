package com.group6.freshfruit.service.farm;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.farm.CropSeasonRequest;
import com.group6.freshfruit.dto.farm.FarmRequest.*;
import com.group6.freshfruit.repository.farm.FarmRepository;
import com.group6.freshfruit.repository.catalog.ProductRepository;
import jakarta.validation.Validator;
import java.io.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.zip.ZipInputStream;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FarmExcelService {
    private static final int LIMIT = 300;
    private static final Map<String,String> HEAD = Map.of(
            "nha-kinh","Tên nhà kính*|Diện tích m²*|Mô tả",
            "giong-cay","Mã sản phẩm*|Tên sản phẩm*|Mật độ cây/m²*|Số ngày*|Hình thức thu*|Quy trình ban đầu*|Quy trình chăm sóc",
            "quy-trinh-canh-tac","Mã tham chiếu*|Nhóm cây · Tên quy trình*|Mục đích*|Ghi chú",
            "giai-doan","Mã tham chiếu*|STT*|Giai đoạn*|Số ngày*|Tưới nước|Bón phân|Sâu bệnh|Môi trường",
            "mua-vu","Nhà kính*|Giống*|Ngày trồng (yyyy-MM-dd)*|Quy trình (trống để trồng mới)");
    private final FarmRepository db;
    private final ProductRepository products;
    private final FarmService farm;
    private final CropSeasonService seasons;
    private final Validator validator;

    public FarmExcelService(FarmRepository db, ProductRepository products, FarmService farm,
                            CropSeasonService seasons, Validator validator) {
        this.db=db;
        this.products=products;
        this.farm=farm;
        this.seasons=seasons;
        this.validator=validator;
    }

    private record Option(long id,String name,long care,long procedure,int days) {}
    private Map<Long,Option> options(String query,Object... args) {
        var result = new LinkedHashMap<Long,Option>();
        for (var r:db.rows(query,args)) {
            var o=new Option(number(r,"id"),r.get("name").toString(),number(r,"aftercare_procedure_id"),
                    number(r,"default_procedure_id"),(int)number(r,"days"));
            result.put(o.id(),o);
        }
        return result;
    }

    private static long number(Map<String,Object> r,String key) {
        return r.get(key) instanceof Number n ? n.longValue() : 0;
    }

    private Map<Integer,Map<Long,Option>> catalog(String kind) {
        var lists = new TreeMap<Integer,Map<Long,Option>>();
        if (!HEAD.containsKey(kind) || kind.equals("giai-doan")) throw ApiException.invalid("file","Loại mẫu không hợp lệ.");
        if (kind.equals("mua-vu")) {
            lists.put(0,options("SELECT id,area_m2,CONCAT(code,' ',name) AS name FROM greenhouses g WHERE shop_id=? AND status_code='active' "
                    +"AND NOT EXISTS (SELECT 1 FROM crop_cycles c WHERE c.greenhouse_id=g.id AND c.occupies_greenhouse=1)",products.shopId()));
            lists.put(1,options("SELECT v.id,v.name,v.aftercare_procedure_id,v.default_procedure_id FROM plant_varieties v JOIN products p ON p.id=v.product_id "
                    +"WHERE v.is_active=1 AND v.density>0 AND v.harvest_type IS NOT NULL AND p.shop_id=?",products.shopId()));
        }
        if (kind.equals("giong-cay") || kind.equals("mua-vu")) {
            String sql="SELECT p.id,p.name,SUM(s.expected_days) days FROM cultivation_procedures p JOIN procedure_stages s ON s.procedure_id=p.id WHERE p.status_code='active' ";
            if (kind.equals("mua-vu")) lists.put(3,options(sql+"GROUP BY p.id"));
            else {
                lists.put(5,options(sql+"AND p.procedure_type='initial' GROUP BY p.id"));
                lists.put(6,options(sql+"AND p.procedure_type='aftercare' GROUP BY p.id"));
            }
        }
        return lists;
    }

    private static String[] headers(String kind) { return HEAD.get(kind).split("[|]"); }

    @Transactional(readOnly=true)
    public byte[] template(String kind) throws IOException {
        var lists=catalog(kind);
        try(var book=new XSSFWorkbook(); var out=new ByteArrayOutputStream()) {
            var style=book.createCellStyle();
            style.setFillForegroundColor(IndexedColors.DARK_GREEN.getIndex());
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var font=book.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            style.setFont(font);
            for(String name: kind.equals("quy-trinh-canh-tac") ? List.of(kind,"giai-doan") : List.of(kind)){
                var sheet=book.createSheet(name);
                sheet.createFreezePane(0,1);
                var header=sheet.createRow(0);
                header.setHeightInPoints(26);
                for(String h:headers(name)) {
                    int col=header.getPhysicalNumberOfCells();
                    var cell=header.createCell(col);
                    cell.setCellValue(h);
                    cell.setCellStyle(style);
                    sheet.setColumnWidth(col, (h.contains("Mô tả") ? 55 : 32)*256);
                }
            }
            var sheet=book.getSheetAt(0);
            if (kind.equals("giong-cay")) {
                int i=0;
                for (var item:pending(false).values()) {
                    if (i==LIMIT) break;
                    var row=sheet.createRow(++i);
                    row.createCell(0).setCellValue(item.get("product_id").toString());
                    row.createCell(1).setCellValue(item.get("name").toString());
                    if(item.get("density")!=null) row.createCell(2).setCellValue(item.get("density").toString());
                    if(item.get("expected_growth_days")!=null) row.createCell(3).setCellValue(item.get("expected_growth_days").toString());
                    if(item.get("default_procedure_id")!=null) row.createCell(5).setCellValue(item.get("default_procedure_id").toString());
                }
            }
            if (kind.equals("giong-cay") || kind.equals("quy-trinh-canh-tac")) {
                boolean variety=kind.equals("giong-cay");
                int column=variety?4:2;
                var helper=sheet.getDataValidationHelper();
                var validation=helper.createValidation(helper.createExplicitListConstraint(variety
                        ? new String[]{"Một lần","Nhiều lần"} : new String[]{"Ban đầu","Chăm sóc"}),
                        new CellRangeAddressList(1,LIMIT,column,column));
                validation.setShowErrorBox(true);
                sheet.addValidationData(validation);
            }
            for(var e:lists.entrySet()){
                if(e.getValue().isEmpty()) continue;
                int col=e.getKey();
                String key="DanhMuc_"+col;
                var ref=book.createSheet(key);
                ref.setColumnWidth(0,65*256);
                int i=0;
                for(var o:e.getValue().values()) ref.createRow(i++).createCell(0).setCellValue(o.id()+" - "+o.name());
                var range=book.createName();
                range.setNameName("Options_"+col);
                range.setRefersToFormula(key+"!$A$1:$A$"+i);
                var helper=sheet.getDataValidationHelper();
                var v=helper.createValidation(helper.createFormulaListConstraint(range.getNameName()),new CellRangeAddressList(1,LIMIT,col,col));
                v.setShowErrorBox(true);
                sheet.addValidationData(v);
            }
            book.write(out);
            return out.toByteArray();
        }
    }

    public record Line(String sheet,int row,List<String> values,String error,String warning) {}
    public record Preview(List<Line> lines,int count,boolean saved) {}
    private record Item(int row,Object data) {}
    private static void check(boolean ok,String message) {
        if (!ok) throw ApiException.invalid("file",message);
    }
    private static long id(String text) { return Long.parseLong(text.split(" - ",2)[0]); }
    private static Option choice(Map<Integer,Map<Long,Option>> lists,int col,String text) {
        Option o=lists.get(col).get(id(text));
        check(o!=null && (text.equals(Long.toString(o.id())) || text.equals(o.id()+" - "+o.name())),
                "Danh mục không hợp lệ hoặc đã thay đổi ở cột "+(col+1)+". Tải lại mẫu.");
        return o;
    }
    private void valid(Object item) {
        for(var e:validator.validate(item)) throw ApiException.invalid("file",e.getPropertyPath()+" "+e.getMessage());
    }
    private static void inspect(MultipartFile file) throws IOException {
        check(!file.isEmpty() && file.getSize()<=2_097_152 && file.getOriginalFilename()!=null
                && file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".xlsx"),"Chỉ nhận .xlsx tối đa 2 MB.");
        try(var zip=new ZipInputStream(file.getInputStream())){
            int total=0,count=0;
            byte[] buffer=new byte[8192];
            for(var entry=zip.getNextEntry();entry!=null;entry=zip.getNextEntry()){
                check(++count<=100 && !entry.getName().toLowerCase(Locale.ROOT).endsWith(".bin"),"Tệp chứa macro hoặc quá nhiều thành phần.");
                for(int n;(n=zip.read(buffer))!=-1;){
                    total+=n;
                    check(total<=12_000_000,"Dữ liệu giải nén quá lớn.");
                }
            }
        }
    }
    private static String value(Cell c) {
        if(c==null) return "";
        return switch(c.getCellType()){
            case BLANK -> "";
            case STRING -> c.getStringCellValue().strip();
            case NUMERIC -> DateUtil.isCellDateFormatted(c) ? c.getLocalDateTimeCellValue().toLocalDate().toString()
                    : BigDecimal.valueOf(c.getNumericCellValue()).stripTrailingZeros().toPlainString();
            default -> throw ApiException.invalid("file","Không nhận công thức, ô lỗi hoặc giá trị logic.");
        };
    }
    private static Sheet sheet(XSSFWorkbook book,String kind) {
        var sheet=book.getSheet(kind);
        check(sheet!=null && sheet.getRow(0)!=null && sheet.getLastRowNum()<=LIMIT,"Thiếu sheet "+kind+" hoặc quá 300 dòng.");
        var names=headers(kind);
        for(int i=0;i<names.length;i++) check(names[i].equals(value(sheet.getRow(0).getCell(i))),"Sai tiêu đề sheet "+kind+". Tải lại mẫu.");
        return sheet;
    }
    private static List<String> cells(Row row,int width) {
        var data=new ArrayList<String>();
        check(row.getLastCellNum()<=width,"Thừa cột so với mẫu.");
        for(int i=0;i<width;i++){
            String v=value(row.getCell(i));
            check(v.length()<=1000,"Ô quá dài.");
            data.add(v);
        }
        return data;
    }
    private record Supplement(long id,GiongCay form) {}

    private Map<Long,Map<String,Object>> pending(boolean lock) {
        var rows=db.rows("SELECT v.id,v.product_id,p.name,v.density,v.expected_growth_days,v.default_procedure_id "
                +"FROM plant_varieties v JOIN products p ON p.id=v.product_id WHERE p.shop_id=? AND v.harvest_type IS NULL "
                +"ORDER BY v.id"+(lock?" FOR UPDATE":""),products.shopId());
        var result=new LinkedHashMap<Long,Map<String,Object>>();
        for(var row:rows) result.put(number(row,"product_id"),row);
        return result;
    }

    @Transactional
    public Preview process(String kind,MultipartFile file,boolean confirm) {
        var lists=catalog(kind);
        var lines=new ArrayList<Line>();
        var items=new ArrayList<Item>();
        var steps=new LinkedHashMap<String,TreeMap<Integer,GiaiDoan>>();
        var keys=new HashSet<String>();
        var references=new HashSet<String>();
        long shop=products.shopId();
        try {
            inspect(file);
            try(var input=file.getInputStream(); var book=new XSSFWorkbook(input)){
                check(!book.isMacroEnabled(),"Không hỗ trợ macro.");
                var missing=kind.equals("giong-cay") ? pending(confirm) : Map.<Long,Map<String,Object>>of();
                for(String name:kind.equals("quy-trinh-canh-tac") ? List.of("giai-doan",kind) : List.of(kind)){
                    for(Row row:sheet(book,name)) {
                        if(row.getRowNum()==0) continue;
                        int line=row.getRowNum()+1;
                        List<String> values=List.of();
                        String warning="",error="";
                        try {
                            values=cells(row,headers(name).length);
                            if(values.stream().allMatch(String::isEmpty)) continue;
                            var v=values.toArray(String[]::new);
                            if(name.equals("giong-cay") && v[4].isEmpty()) continue;
                            String[] names=headers(name);
                            for(int i=0;i<names.length;i++) if(names[i].endsWith("*")) check(!v[i].isBlank(),"Thiếu "+names[i]);
                            String key;
                            Object data;
                            switch(name){
                                case "giai-doan" -> {
                                    int n=Integer.parseInt(v[1]);
                                    check(n>0,"STT phải dương.");
                                    var stage=new GiaiDoan(v[2],Integer.valueOf(v[3]),v[4],v[5],v[6],v[7]);
                                    valid(stage);
                                    check(steps.computeIfAbsent(v[0],k->new TreeMap<>()).putIfAbsent(n,stage)==null,"Trùng STT giai đoạn.");
                                    lines.add(new Line(name,line,values,"",""));
                                    continue;
                                }
                                case "nha-kinh" -> {
                                    key=v[0];
                                    check(!db.exists("SELECT COUNT(*) FROM greenhouses WHERE shop_id=? AND name=?",shop,key),"Nhà kính đã tồn tại.");
                                    data=new NhaKinh(null,key,new BigDecimal(v[1].replace(',','.')),v[2]);
                                }
                                case "quy-trinh-canh-tac" -> {
                                    farm.validateGroup(v[1]);
                                    long type=farm.genericType();
                                    check(List.of("Ban đầu","Chăm sóc").contains(v[2]),"Chọn Ban đầu hoặc Chăm sóc.");
                                    check(references.add(v[0]),"Trùng mã tham chiếu.");
                                    var stages=steps.get(v[0]);
                                    check(stages!=null && stages.lastKey()==stages.size(),"Thiếu giai đoạn hoặc STT không liên tục từ 1.");
                                    key=type+"/"+v[1];
                                    check(!db.exists("SELECT COUNT(*) FROM cultivation_procedures WHERE plant_type_id=? AND name=?",type,v[1]),"Quy trình đã tồn tại.");
                                    data=new QuyTrinh(v[2].equals("Ban đầu")?"initial":"aftercare",v[1],v[3],List.copyOf(stages.values()));
                                }
                                case "giong-cay" -> {
                                    var rowData=missing.get(Long.parseLong(v[0]));
                                    check(rowData!=null && rowData.get("name").equals(v[1]),"Sản phẩm không khớp hoặc giống đã được bổ sung.");
                                    key=rowData.get("product_id").toString();
                                    check(List.of("Một lần","Nhiều lần").contains(v[4]),"Chọn Một lần hoặc Nhiều lần.");
                                    boolean multiple=v[4].equals("Nhiều lần");
                                    check(multiple==!v[6].isBlank(),"Chỉ giống thu nhiều lần cần quy trình chăm sóc.");
                                    var form=new GiongCay(new BigDecimal(v[2].replace(',','.')),Integer.valueOf(v[3]),
                                            multiple?"multiple":"single",choice(lists,5,v[5]).id(),multiple?choice(lists,6,v[6]).id():null);
                                    check(FarmService.matchesGroup(v[1],choice(lists,5,v[5]).name()),"Sai nhóm cây của quy trình ban đầu.");
                                    if (multiple) check(FarmService.matchesGroup(v[1],choice(lists,6,v[6]).name()),"Sai nhóm cây của quy trình chăm sóc.");
                                    valid(form);
                                    data=new Supplement(number(rowData,"id"),form);
                                }
                                default -> {
                                    var house=choice(lists,0,v[0]);
                                    var variety=choice(lists,1,v[1]);
                                    var proc=v[3].isBlank()?lists.get(3).get(variety.procedure()):choice(lists,3,v[3]);
                                    check(proc!=null && (proc.id()==variety.procedure() || proc.id()==variety.care()),"Chọn quy trình phù hợp với giống.");
                                    LocalDate date=LocalDate.parse(v[2]);
                                    CropSeasonService.requireCurrentStart(date);
                                    var end=date.plusDays(Math.max(1,proc.days()-1));
                                    key=Long.toString(house.id());
                                    check(!db.exists("SELECT COUNT(*) FROM crop_cycles WHERE greenhouse_id=? AND status_code='planned' AND start_date<=? AND expected_harvest_date>=?",house.id(),end,date),"Nhà kính có kế hoạch trùng lịch.");
                                    data=new CropSeasonRequest(house.id(),variety.id(),proc.id(),date,end);
                                    warning="Dự kiến thu "+end+" theo "+proc.name();
                                }
                            }
                            valid(data);
                            check(keys.add(key.toLowerCase(Locale.ROOT)),"Trùng dữ liệu trong file.");
                            items.add(new Item(line,data));
                        } catch(ApiException ex){ error=ex.getMessage(); }
                        catch(IllegalArgumentException | java.time.DateTimeException ex){ error="Kiểm tra mã, số hoặc ngày yyyy-MM-dd."; }
                        lines.add(new Line(name,line,values,error,warning));
                    }
                }
            }
        } catch(ApiException ex){throw ex;}
        catch(IOException | org.apache.poi.UnsupportedFileFormatException | org.apache.poi.ooxml.POIXMLException | org.apache.poi.openxml4j.exceptions.InvalidOperationException ex){
            throw ApiException.invalid("file","Không đọc được tệp. Hãy dùng mẫu .xlsx mới nhất.");
        }
        for(var ref:steps.keySet()) if(!references.contains(ref))
            lines.add(new Line("giai-doan",0,List.of(ref),"Không tìm thấy mã tham chiếu trên sheet quy trình.",""));
        check(!lines.isEmpty(),kind.equals("giong-cay")?"Chọn hình thức thu cho ít nhất một giống.":"Mẫu chưa có dữ liệu.");
        if(!confirm || lines.stream().anyMatch(l->!l.error().isEmpty())) return new Preview(lines,items.size(),false);
        // Khóa shop khi xác nhận để hai lượt nhập đồng thời không cùng tạo nhà kính trùng tên.
        db.rows("SELECT id FROM shops WHERE id=? FOR UPDATE",shop);
        for(var item:items){
            try {
                switch(item.data()){
                    case NhaKinh h -> {
                        check(db.rows("SELECT id FROM greenhouses WHERE shop_id=? AND name=? FOR UPDATE",shop,h.name()).isEmpty(),"Nhà kính đã tồn tại.");
                        farm.createGreenhouse(h);
                    }
                    case Supplement itemData -> farm.updateVariety(itemData.id(),itemData.form());
                    case QuyTrinh q -> farm.createProcedure(q);
                    case CropSeasonRequest c -> {
                        check(db.rows("SELECT id FROM crop_cycles WHERE greenhouse_id=? AND status_code='planned' AND start_date<=? AND expected_harvest_date>=? FOR UPDATE",
                                c.greenhouse_id(),c.expected_harvest_date(),c.start_date()).isEmpty(),"Trùng kế hoạch.");
                        seasons.create(c);
                    }
                    default -> throw new IllegalStateException();
                }
            }catch(ApiException e){throw ApiException.invalid("file","Dòng "+item.row()+": "+e.getMessage());}
        }
        return new Preview(lines,items.size(),true);
    }
}
