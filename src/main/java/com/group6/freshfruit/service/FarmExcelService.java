package com.group6.freshfruit.service;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.CropSeasonRequest;
import com.group6.freshfruit.dto.FarmRequest.*;
import com.group6.freshfruit.repository.FarmRepository;
import com.group6.freshfruit.repository.ProductRepository;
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
            "cay-trong","Loại cây*|Hạn dùng (ngày)|Tên giống|Mật độ cây/m²|Số ngày sinh trưởng|Mô tả|Quy trình",
            "loai-cay","Tên loại cây*|Hạn dùng mặc định (ngày)*",
            "nha-kinh","Tên nhà kính*|Diện tích m²*|Mô tả",
            "giong-cay","Tên giống*|Loại cây*|Mật độ cây/m²*|Số ngày*|Mô tả*|Quy trình",
            "quy-trinh-canh-tac","Mã tham chiếu*|Tên quy trình*|Loại cây*|Ghi chú",
            "giai-doan","Mã tham chiếu*|STT*|Giai đoạn*|Số ngày*|Tưới nước|Bón phân|Sâu bệnh|Môi trường",
            "mua-vu","Nhà kính*|Giống*|Ngày trồng (yyyy-MM-dd)*|Quy trình thay thế");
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

    private record Option(long id,String name,long type,long procedure,int days) {}
    private Map<Long,Option> options(String query,Object... args) {
        var result = new LinkedHashMap<Long,Option>();
        for (var r:db.rows(query,args)) {
            var o=new Option(number(r,"id"),r.get("name").toString(),number(r,"plant_type_id"),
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
        if (kind.equals("quy-trinh-canh-tac") || kind.equals("giong-cay"))
            lists.put(kind.equals("giong-cay") ? 1 : 2, options("SELECT id,name FROM plant_types WHERE is_active=1 AND name<>? ORDER BY name", FarmService.GENERIC_TYPE));
        if (kind.equals("mua-vu")) {
            lists.put(0,options("SELECT id,area_m2,CONCAT(code,' ',name) AS name FROM greenhouses g WHERE shop_id=? AND status_code='active' "
                    +"AND NOT EXISTS (SELECT 1 FROM crop_cycles c WHERE c.greenhouse_id=g.id AND c.occupies_greenhouse=1)",products.shopId()));
            lists.put(1,options("SELECT v.id,v.name,v.plant_type_id,v.default_procedure_id FROM plant_varieties v JOIN products p ON p.id=v.product_id "
                    +"WHERE v.is_active=1 AND v.density>0 AND p.shop_id=?",products.shopId()));
        }
        if(kind.equals("giong-cay") || kind.equals("mua-vu") || kind.equals("cay-trong"))
            lists.put(kind.equals("cay-trong") ? 6 : kind.equals("giong-cay") ? 5 : 3,options("SELECT p.id,p.name,p.plant_type_id,SUM(s.expected_days) days FROM cultivation_procedures p "
                    +"JOIN procedure_stages s ON s.procedure_id=p.id WHERE p.status_code='active' GROUP BY p.id"));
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
                if (kind.equals("cay-trong")) book.setSheetHidden(book.getSheetIndex(ref),true);
                v.setShowErrorBox(!kind.equals("cay-trong"));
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
    private record TypeInfo(long id, String name, int days, boolean active) {}
    private record VarietyRow(String type, String name, BigDecimal density, int days, String traits, Long procedure) {}

    private static String clean(String s) {
        return s.replaceAll("(?U)\\s+", " ").strip();
    }

    private static String key(String s) {
        return clean(s).toLowerCase(Locale.ROOT);
    }

    private Map<String,TypeInfo> types() {
        var types = new HashMap<String,TypeInfo>();
        for (var row : db.rows("SELECT id,name,shelf_life_days,is_active+0 AS enabled FROM plant_types")) {
            String name = row.get("name").toString();
            types.put(key(name),new TypeInfo(number(row,"id"),name,(int)number(row,"shelf_life_days"),number(row,"enabled")==1));
        }
        return types;
    }

    private Long procedure(String input, TypeInfo type, Collection<Option> options) {
        if (input.isBlank()) return null;
        var matches = options.stream().filter(o -> o.type()==type.id() &&
                (key(o.name()).equals(key(input)) || key(o.id()+" - "+o.name()).equals(key(input)))).toList();
        check(matches.size()==1,"Chọn quy trình đang hoạt động cùng loại cây hoặc để trống.");
        return matches.getFirst().id();
    }

    private Preview plants(Sheet sheet, Map<Long,Option> procedures, long shop, boolean confirm) {
        var types=types();
        var existing=new HashSet<String>();
        for (var row:db.rows("SELECT plant_type_id,name FROM plant_varieties"))
            existing.add(row.get("plant_type_id")+"/"+key(row.get("name").toString()));
        var pending=new HashSet<String>();
        for (var row:db.rows("SELECT p.name FROM products p JOIN categories c ON c.id=p.category_id WHERE p.shop_id=? AND c.name=?",shop,FarmService.PENDING))
            pending.add(key(row.get("name").toString()));
        var lines=new ArrayList<Line>();
        var added=new LinkedHashMap<String,PlantType>();
        var varieties=new LinkedHashMap<String,VarietyRow>();
        for (Row row:sheet) {
            if (row.getRowNum()==0) continue;
            List<String> values=List.of();
            String warning="",error="";
            try {
                values=cells(row,7);
                if (values.stream().allMatch(String::isBlank)) continue;
                String name=clean(values.get(0)), k=key(name);
                check(!name.isEmpty() && name.length()<=150,"Tên loại cây phải từ 1 đến 150 ký tự.");
                check(!k.equals(key(FarmService.GENERIC_TYPE)),"Tên loại cây dành riêng cho shop.");
                var type=types.get(k);
                boolean fresh=type==null;
                check(!fresh || !values.get(1).isBlank(),"Nhập hạn dùng cho loại cây mới.");
                int shelf=values.get(1).isBlank()?type.days():Integer.parseInt(values.get(1));
                check(shelf>0,"Hạn dùng phải là số ngày nguyên dương.");
                if (fresh) type=new TypeInfo(0,name,shelf,true);
                check(type.active(),"Loại cây đã ngừng sử dụng.");
                check(type.days()==shelf,"Hạn dùng không khớp. Giá trị đã khai báo là "+type.days()+" ngày.");
                if (values.subList(2,7).stream().allMatch(String::isBlank)) {
                    check(fresh,"Loại cây đã tồn tại. Nhập thêm giống hoặc bỏ dòng này.");
                    warning="Tạo loại cây "+name;
                } else {
                    String variety=clean(values.get(2)), vk=key(variety);
                    check(!variety.isEmpty() && variety.length()<=150,"Tên giống phải từ 1 đến 150 ký tự.");
                    FarmService.checkVarietyName(type.name(),variety);
                    check(!existing.contains(type.id()+"/"+vk),"Giống đã tồn tại.");
                    check(!pending.contains(vk),"Tên sản phẩm nháp đã tồn tại.");
                    check(!varieties.containsKey(vk),"Trùng tên giống trong file.");
                    BigDecimal density=new BigDecimal(values.get(3).replace(',','.'));
                    check(density.signum()>0 && density.scale()<=4 && density.precision()-density.scale()<=6,"Mật độ phải dương, tối đa 6 số nguyên và 4 số thập phân.");
                    int days=Integer.parseInt(values.get(4));
                    check(days>0,"Số ngày sinh trưởng phải dương.");
                    check(!values.get(5).isBlank(),"Thiếu mô tả giống.");
                    Long proc=procedure(values.get(6),type,procedures.values());
                    varieties.put(vk,new VarietyRow(k,variety,density,days,values.get(5),proc));
                    warning=(fresh?"Tạo loại mới":"Dùng lại loại cây")+" · Tạo giống và sản phẩm nháp "+variety;
                }
                if (fresh) {
                    types.put(k,type);
                    added.put(k,new PlantType(name,shelf));
                }
            } catch (ApiException e) { error=e.getMessage(); }
            catch (NumberFormatException e) { error="Kiểm tra hạn dùng, mật độ và số ngày sinh trưởng."; }
            lines.add(new Line("cay-trong",row.getRowNum()+1,values,error,warning));
        }
        check(!lines.isEmpty(),"Mẫu chưa có dữ liệu.");
        int count=(int)lines.stream().filter(l -> l.error().isEmpty()).count();
        if (!confirm || count!=lines.size()) return new Preview(lines,count,false);
        try {
            db.rows("SELECT id FROM shops WHERE id=? FOR UPDATE",shop);
            lockSelections(types, varieties.values());
            if (!added.isEmpty()) {
                var args=new ArrayList<Object>();
                added.values().forEach(t -> Collections.addAll(args,t.name(),t.shelf_life_days()));
                insertRows("plant_types(name,shelf_life_days,is_active)","(?,?,1)",added.size(),args);
                types=types();
            }
            if (!varieties.isEmpty()) saveVarieties(shop,types,varieties.values());
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw ApiException.conflict("file","Tên loại, giống hoặc sản phẩm trùng trong MySQL. Chưa lưu dòng nào.");
        }
        return new Preview(lines,count,true);
    }

    private void lockSelections(Map<String,TypeInfo> types, Collection<VarietyRow> rows) {
        var selected = new HashMap<Long,TypeInfo>();
        var procedures = new HashMap<Long,Long>();
        for (var row:rows) {
            var type=types.get(row.type());
            if (type.id()!=0) selected.put(type.id(),type);
            if (row.procedure()!=null) procedures.put(row.procedure(),type.id());
        }
        if (!selected.isEmpty()) {
            String params=String.join(",",Collections.nCopies(selected.size(),"?"));
            var current=db.rows("SELECT id,name,shelf_life_days FROM plant_types WHERE is_active=1 AND id IN ("+params+") FOR UPDATE",selected.keySet().toArray());
            check(current.size()==selected.size(),"Loại cây đã thay đổi. Hãy kiểm tra lại.");
            for (var row:current) {
                var type=selected.get(number(row,"id"));
                check(type.name().equals(row.get("name")) && type.days()==number(row,"shelf_life_days"),"Loại cây đã thay đổi. Hãy kiểm tra lại.");
            }
        }
        if (!procedures.isEmpty()) {
            String params=String.join(",",Collections.nCopies(procedures.size(),"?"));
            var current=db.rows("SELECT id,plant_type_id FROM cultivation_procedures WHERE status_code='active' AND id IN ("+params+") FOR UPDATE",procedures.keySet().toArray());
            check(current.size()==procedures.size() && current.stream().allMatch(r -> procedures.get(number(r,"id"))==number(r,"plant_type_id")),
                    "Quy trình đã thay đổi. Hãy kiểm tra lại.");
        }
    }

    // Tên bảng và mẫu tham số chỉ lấy từ hằng trong mã. Dữ liệu Excel luôn truyền qua tham số.
    private void insertRows(String table,String tuple,int size,List<Object> args) {
        int written=db.update("INSERT INTO "+table+" VALUES "+String.join(",",Collections.nCopies(size,tuple)),args.toArray());
        check(written==size,"Không thể lưu trọn lô cây trồng.");
    }

    private void saveVarieties(long shop, Map<String,TypeInfo> types, Collection<VarietyRow> rows) {
        long category=farm.pendingCategory(shop);
        var args=new ArrayList<Object>();
        for (var v:rows) Collections.addAll(args,shop,category,types.get(v.type()).id(),v.name(),v.traits());
        insertRows("products(shop_id,category_id,plant_type_id,name,description,status_code)","(?,?,?,?,?,'draft')",rows.size(),args);
        var ids=new HashMap<String,Long>();
        for (var p:db.rows("SELECT id,name FROM products WHERE category_id=?",category))
            ids.put(p.get("name").toString(),number(p,"id"));
        args.clear();
        for (var v:rows) {
            Long product=ids.get(v.name());
            check(product!=null,"Không xác định được sản phẩm nháp.");
            Collections.addAll(args,types.get(v.type()).id(),v.name(),v.traits(),v.days(),product,v.density(),v.procedure());
        }
        insertRows("plant_varieties(plant_type_id,name,traits,expected_growth_days,suitable_conditions,is_active,product_id,density,default_procedure_id)",
                "(?,?,?,?,'',1,?,?,?)",rows.size(),args);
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
                if (kind.equals("cay-trong")) return plants(sheet(book,kind),lists.get(6),shop,confirm);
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
                                case "loai-cay" -> {
                                    key=v[0];
                                    check(!FarmService.GENERIC_TYPE.equalsIgnoreCase(key) && !db.exists("SELECT COUNT(*) FROM plant_types WHERE name=?",key),"Tên loại cây đã tồn tại hoặc dành riêng cho shop.");
                                    data=new PlantType(key,Integer.valueOf(v[1]));
                                }
                                case "nha-kinh" -> {
                                    key=v[0];
                                    check(!db.exists("SELECT COUNT(*) FROM greenhouses WHERE shop_id=? AND name=?",shop,key),"Nhà kính đã tồn tại.");
                                    data=new NhaKinh(null,key,new BigDecimal(v[1].replace(',','.')),v[2]);
                                }
                                case "quy-trinh-canh-tac" -> {
                                    long type=choice(lists,2,v[2]).id();
                                    check(references.add(v[0]),"Trùng mã tham chiếu.");
                                    var stages=steps.get(v[0]);
                                    check(stages!=null && stages.lastKey()==stages.size(),"Thiếu giai đoạn hoặc STT không liên tục từ 1.");
                                    key=type+"/"+v[1];
                                    check(!db.exists("SELECT COUNT(*) FROM cultivation_procedures WHERE plant_type_id=? AND name=?",type,v[1]),"Quy trình đã tồn tại.");
                                    data=new QuyTrinh(type,v[1],v[3],List.copyOf(stages.values()));
                                }
                                case "giong-cay" -> {
                                    var selectedType=choice(lists,1,v[1]);
                                    long type=selectedType.id();
                                    FarmService.checkVarietyName(selectedType.name(),v[0]);
                                    var proc=v[5].isBlank()?null:choice(lists,5,v[5]);
                                    check(proc==null || proc.type()==type,"Quy trình khác loại cây.");
                                    key=v[0];
                                    check(!db.exists("SELECT COUNT(*) FROM plant_varieties WHERE plant_type_id=? AND name=?",type,key),"Giống đã tồn tại.");
                                    check(!db.exists("SELECT COUNT(*) FROM products p JOIN categories c ON c.id=p.category_id WHERE p.shop_id=? AND c.name=? AND p.name=?",shop,FarmService.PENDING,key),"Trùng tên sản phẩm chờ phân loại.");
                                    warning="Tạo sản phẩm nháp "+key;
                                    data=new GiongCay(type,key,new BigDecimal(v[2].replace(',','.')),proc==null?null:proc.id(),v[4],Integer.valueOf(v[3]),null);
                                }
                                default -> {
                                    var house=choice(lists,0,v[0]);
                                    var variety=choice(lists,1,v[1]);
                                    var proc=v[3].isBlank()?lists.get(3).get(variety.procedure()):choice(lists,3,v[3]);
                                    check(proc!=null && proc.type()==variety.type(),"Chọn quy trình phù hợp với giống.");
                                    LocalDate date=LocalDate.parse(v[2]);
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
        check(!lines.isEmpty(),"Mẫu chưa có dữ liệu.");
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
                    case PlantType t -> farm.createPlantType(t);
                    case GiongCay g -> farm.createVariety(g);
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
