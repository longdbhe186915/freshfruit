import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.regex.*;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/** Cong cu thu cong; chi --apply moi thay schema, khong chay seed/job cua ung dung. */
class UpdateSupplierDocuments {
    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration(DataSourceAutoConfiguration.class)
    static class KetNoi {}

    static final Path SQL = Path.of("tools/db/20261215-supplier-documents.sql");
    static final List<String> TABLES = List.of("suppliers", "purchase_receipts");
    static final Pattern URL = Pattern.compile("https?://(?:(?!https?://)[^\\s<>\"'\\[\\]{}])+", Pattern.CASE_INSENSITIVE);
    static final ObjectMapper JSON = new ObjectMapper();

    static List<String> links(String note) {
        var result = new ArrayList<String>();
        var matcher = URL.matcher(Objects.toString(note, ""));
        while (matcher.find()) {
            String value = matcher.group().replaceAll("[.,;:!?)]+$", "");
            if (!result.contains(value)) result.add(value);
        }
        return result;
    }

    static List<Map<String, Object>> rows(Connection c, String sql, Object... args) throws SQLException {
        try (var ps = c.prepareStatement(sql)) {
            for (int i=0;i<args.length;i++) ps.setObject(i+1,args[i]);
            try (var rs=ps.executeQuery()) {
                var result=new ArrayList<Map<String,Object>>(); var meta=rs.getMetaData();
                while(rs.next()) {
                    var row=new LinkedHashMap<String,Object>();
                    for(int i=1;i<=meta.getColumnCount();i++) {
                        Object value=rs.getObject(i);
                        row.put(meta.getColumnLabel(i), value instanceof java.util.Date ? value.toString() : value);
                    }
                    result.add(row);
                }
                return result;
            }
        }
    }
    static int update(Connection c, String sql, Object... args) throws SQLException {
        try(var ps=c.prepareStatement(sql)) {
            for(int i=0;i<args.length;i++) ps.setObject(i+1,args[i]);
            return ps.executeUpdate();
        }
    }
    static void write(Path path,Object value) throws Exception {
        Files.writeString(path,JSON.writerWithDefaultPrettyPrinter().writeValueAsString(value),StandardOpenOption.CREATE_NEW);
    }
    static Map<String,Object> snapshot(Connection c) throws SQLException {
        var result=new LinkedHashMap<String,Object>();
        result.put("database",c.getCatalog()); result.put("server_version",c.getMetaData().getDatabaseProductVersion());
        for(String table:TABLES) {
            result.put(table,rows(c,"SELECT * FROM "+table+" ORDER BY id"));
            result.put(table+"_ddl",rows(c,"SHOW CREATE TABLE "+table));
        }
        return result;
    }

    /** Chi tao cac cot/check con thieu; cot cung ten nhung sai kieu thi dung. */
    static List<String> pendingDdl(Connection c) throws Exception {
        var result=new ArrayList<String>();
        String sql=Files.readString(SQL).replaceAll("(?m)^--.*$","");
        for(String statement:sql.split(";")) {
            statement=statement.trim(); if(statement.isEmpty()) continue;
            String table=statement.split("\\s+")[2];
            if(!TABLES.contains(table)) throw new IllegalStateException("Table ngoai pham vi");
            var additions=new ArrayList<String>();
            for(String line:statement.substring(("ALTER TABLE "+table).length()).strip().split("\\R")) {
                String clause=line.trim().replaceFirst(",$","");
                String name=clause.split("\\s+")[2];
                if(clause.startsWith("ADD COLUMN ")) {
                    var found=rows(c,"SELECT COLUMN_TYPE,IS_NULLABLE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=? AND COLUMN_NAME=?",table,name);
                    if(found.isEmpty()) additions.add(clause);
                    else {
                        String expected=clause.contains("VARCHAR(500)")?"varchar(500)":"date";
                        if(!expected.equalsIgnoreCase(found.getFirst().get("COLUMN_TYPE").toString()) || !"YES".equals(found.getFirst().get("IS_NULLABLE")))
                            throw new IllegalStateException("Cot da co nhung sai kieu/NULL: "+table+"."+name);
                    }
                } else if(clause.startsWith("ADD CONSTRAINT ")) {
                    var found=rows(c,"SELECT CONSTRAINT_TYPE,ENFORCED FROM information_schema.TABLE_CONSTRAINTS WHERE CONSTRAINT_SCHEMA=DATABASE() AND TABLE_NAME=? AND CONSTRAINT_NAME=?",table,name);
                    if(found.isEmpty()) additions.add(clause);
                    else if(!"CHECK".equals(found.getFirst().get("CONSTRAINT_TYPE")) || !"YES".equals(found.getFirst().get("ENFORCED")))
                        throw new IllegalStateException("Constraint khong duoc enforce: "+name);
                } else throw new IllegalStateException("DDL khong ho tro: "+clause);
            }
            if(!additions.isEmpty()) result.add("ALTER TABLE "+table+" "+String.join(", ",additions));
        }
        return result;
    }

    static List<Map<String,Object>> backfill(Connection c, Path report) throws Exception {
        c.setAutoCommit(false);
        try {
            var changes=backfillLocked(c,report);
            c.commit(); return changes;
        } catch(Exception e) { c.rollback(); throw e; }
        finally { c.setAutoCommit(true); }
    }

    static List<Map<String,Object>> backfillLocked(Connection c, Path report) throws Exception {
            var changes=new ArrayList<Map<String,Object>>();
            var receipts=rows(c,"SELECT id,receipt_no,note,document_url FROM purchase_receipts ORDER BY id FOR UPDATE");
            for(var row:receipts) {
                var found=links((String)row.get("note"));
                if(found.isEmpty()) continue;
                String first=found.getFirst();
                String status;
                if(row.get("document_url")!=null) status=first.equals(row.get("document_url"))?"already_copied":"manual_existing_document";
                else if(!first.startsWith("https://") || first.length()>500) status="manual_invalid_first_link";
                else status="copy_first_link";
                var change=new LinkedHashMap<String,Object>();
                change.put("receipt_id",row.get("id")); change.put("receipt_no",row.get("receipt_no"));
                change.put("status",status); change.put("first_link",first);
                change.put("other_links",found.subList(1,found.size()));
                change.put("existing_document_url",row.get("document_url"));
                changes.add(change);
            }
            // Bao cao duoc ghi truoc COMMIT; note goc van giu nguyen tren DB.
            write(report,changes);
            for(var change:changes) {
                if(!"copy_first_link".equals(change.get("status"))) continue;
                if(update(c,"UPDATE purchase_receipts SET document_url=? WHERE id=? AND document_url IS NULL",change.get("first_link"),change.get("receipt_id"))!=1)
                    throw new IllegalStateException("Phieu da doi trong luc migration");
            }
            return changes;
    }

    static void reject(Connection c,String sql,Object...args) throws SQLException {
        var point=c.setSavepoint();
        try {
            update(c,sql,args); throw new AssertionError("DB chap nhan du lieu vi pham CHECK");
        } catch(SQLException e) {
            if(e.getErrorCode()!=3819) throw e;
        } finally { c.rollback(point); }
    }

    /** UPDATE fixture tren dong da co, luon ROLLBACK, khong de lai gia tri test. */
    static void verifyChecks(Connection c) throws Exception {
        var before=snapshot(c);
        c.setAutoCommit(false);
        try {
            var suppliers=rows(c,"SELECT id FROM suppliers ORDER BY id LIMIT 1 FOR UPDATE");
            var receipts=rows(c,"SELECT id FROM purchase_receipts ORDER BY id LIMIT 1 FOR UPDATE");
            if(suppliers.isEmpty() || receipts.isEmpty()) throw new IllegalStateException("Can it nhat mot dong moi bang de verify rollback");
            Object supplier=suppliers.getFirst().get("id"), receipt=receipts.getFirst().get("id");
            update(c,"UPDATE suppliers SET contract_url=NULL,contract_signed_on=NULL,contract_valid_to=NULL WHERE id=?",supplier);
            update(c,"UPDATE suppliers SET contract_url='https://drive.google.com/folder-demo',contract_signed_on='2026-12-15',contract_valid_to='2026-12-15' WHERE id=?",supplier);
            for(String invalid:List.of("http://drive.google.com/example","HTTPS://drive.google.com/example","xhttps://example.com","")) {
                reject(c,"UPDATE suppliers SET contract_url=? WHERE id=?",invalid,supplier);
                reject(c,"UPDATE purchase_receipts SET document_url=? WHERE id=?",invalid,receipt);
            }
            reject(c,"UPDATE suppliers SET contract_valid_to='2026-12-14' WHERE id=?",supplier);
            update(c,"UPDATE suppliers SET contract_signed_on=NULL,contract_valid_to='2026-01-01' WHERE id=?",supplier);
            update(c,"UPDATE suppliers SET contract_signed_on='2027-01-01',contract_valid_to=NULL WHERE id=?",supplier);
            update(c,"UPDATE purchase_receipts SET document_url='https://drive.google.com/example',supplier_delivered_on='2026-12-14' WHERE id=?",receipt);
            update(c,"UPDATE purchase_receipts SET document_url=NULL,supplier_delivered_on=NULL WHERE id=?",receipt);
            verifyBackfill(c,receipt);
        } finally { c.rollback(); c.setAutoCommit(true); }
        var after=snapshot(c);
        for(String table:TABLES) if(!before.get(table).equals(after.get(table))) throw new AssertionError("Gia tri test chua rollback het: "+table);
        System.out.println("VERIFY: HTTPS/date/NULL checks PASS; test UPDATEs rolled back.");
    }

    static void verifyBackfill(Connection c,Object receipt) throws Exception {
        Path reports=Files.createTempDirectory("freshfruit-document-rollback-test-");
        String note="Chung tu [dau](https://drive.google.com/file/d/first), https://drive.google.com/file/d/second.";
        update(c,"UPDATE purchase_receipts SET note=?,document_url=NULL WHERE id=?",note,receipt);
        var copied=backfillLocked(c,reports.resolve("copied.json"));
        var actual=rows(c,"SELECT note,document_url FROM purchase_receipts WHERE id=?",receipt).getFirst();
        if(!note.equals(actual.get("note")) || !"https://drive.google.com/file/d/first".equals(actual.get("document_url"))) throw new AssertionError("Backfill khong giu note/link dau");
        var report=copied.stream().filter(r->r.get("receipt_id").equals(receipt)).findFirst().orElseThrow();
        if(!List.of("https://drive.google.com/file/d/second").equals(report.get("other_links"))) throw new AssertionError("Thieu bao cao link du");
        update(c,"UPDATE purchase_receipts SET document_url='https://drive.google.com/existing' WHERE id=?",receipt);
        backfillLocked(c,reports.resolve("existing.json"));
        if(!"https://drive.google.com/existing".equals(rows(c,"SELECT document_url FROM purchase_receipts WHERE id=?",receipt).getFirst().get("document_url"))) throw new AssertionError("Ghi de link da co");
        update(c,"UPDATE purchase_receipts SET note='http://example.com/first https://drive.google.com/second',document_url=NULL WHERE id=?",receipt);
        backfillLocked(c,reports.resolve("invalid.json"));
        if(rows(c,"SELECT document_url FROM purchase_receipts WHERE id=?",receipt).getFirst().get("document_url")!=null) throw new AssertionError("Khong duoc bo qua link HTTP dau tien");
        System.out.println("VERIFY: first-link copy, extra-link report, note preservation, existing-link/HTTP guards PASS (rollback fixture).");
    }

    @SuppressWarnings("unchecked")
    static void verifyOriginal(Connection c,Map<String,Object> before) throws Exception {
        for(String table:TABLES) {
            for(var old:(List<Map<String,Object>>)before.get(table)) {
                var current=rows(c,"SELECT * FROM "+table+" WHERE id=?",old.get("id"));
                if(current.size()!=1) throw new IllegalStateException("Mat dong cu: "+table);
                for(var entry:old.entrySet()) {
                    if(entry.getKey().equals("document_url")) continue;
                    if(!Objects.equals(entry.getValue(),current.getFirst().get(entry.getKey())))
                        throw new IllegalStateException("Du lieu cu thay doi: "+table+" id="+old.get("id")+" column="+entry.getKey());
                }
            }
        }
        System.out.println("VERIFY: all original rows/columns and notes preserved.");
    }

    static void selfTest() {
        if(!links("Hoa don [A](https://drive.google.com/a), https://drive.google.com/b. https://drive.google.com/a").equals(List.of("https://drive.google.com/a","https://drive.google.com/b"))) throw new AssertionError("Multi-link parser");
        if(!links("http://example.com/a,https://drive.google.com/b").equals(List.of("http://example.com/a","https://drive.google.com/b"))) throw new AssertionError("First HTTP link must not disappear");
        if(!links(null).isEmpty() || !links("Khong co link").isEmpty()) throw new AssertionError("Empty parser");
        System.out.println("SELF-TEST PASS: URL order, duplicate/punctuation/markdown and empty notes.");
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("spring.devtools.restart.enabled","false");
        if(Arrays.equals(args,new String[]{"--self-test"})) { selfTest(); return; }
        if(args.length<1 || !List.of("--inspect","--apply","--verify").contains(args[0])) throw new IllegalArgumentException("--inspect | --apply database backup-directory | --verify database");
        try(var context=new SpringApplicationBuilder(KetNoi.class).web(WebApplicationType.NONE).run("--spring.main.banner-mode=off","--spring.devtools.restart.enabled=false","--logging.level.root=ERROR");
            var c=context.getBean(DataSource.class).getConnection()) {
            System.out.println("DATABASE="+c.getCatalog()+" VERSION="+c.getMetaData().getDatabaseProductVersion());
            if(args[0].equals("--inspect")) {
                var ddl=pendingDdl(c);
                System.out.println("PENDING_ALTER_TABLE="+ddl.size());
                for(String table:TABLES) System.out.println(table+" rows="+rows(c,"SELECT COUNT(*) AS n FROM "+table).getFirst().get("n"));
                var notes=rows(c,"SELECT note FROM purchase_receipts WHERE note IS NOT NULL");
                System.out.println("NOTES_WITH_LINKS="+notes.stream().filter(r->!links((String)r.get("note")).isEmpty()).count());
                System.out.println("NOTES_WITH_MULTIPLE_LINKS="+notes.stream().filter(r->links((String)r.get("note")).size()>1).count());
                return;
            }
            if(args.length<2 || !args[1].equals(c.getCatalog())) throw new IllegalStateException("Database khong khop ten duoc chi dinh");
            if(args[0].equals("--verify")) { if(!pendingDdl(c).isEmpty()) throw new IllegalStateException("Migration chua du"); verifyChecks(c); return; }
            if(args.length!=3) throw new IllegalArgumentException("Can backup-directory moi");
            try(var lock=c.prepareStatement("SELECT GET_LOCK('freshfruit:supplier-documents:v1',10)" );var rs=lock.executeQuery()) {
                rs.next(); if(rs.getInt(1)!=1) throw new IllegalStateException("Migration khac dang chay");
            }
            try {
                var ddl=pendingDdl(c); var before=snapshot(c);
                Path output=Path.of(args[2]).toAbsolutePath().normalize();
                if(output.startsWith(Path.of("").toAbsolutePath().normalize())) throw new IllegalArgumentException("Backup phai nam ngoai repo");
                Files.createDirectories(output.getParent()); Files.createDirectory(output);
                write(output.resolve("before.json"),before);
                for(String statement:ddl) update(c,statement);
                var changes=backfill(c,output.resolve("receipt-link-report.json"));
                verifyChecks(c); verifyOriginal(c,before);
                if(!pendingDdl(c).isEmpty()) throw new IllegalStateException("Migration chua du");
                write(output.resolve("after.json"),snapshot(c));
                System.out.println("APPLIED_ALTER_TABLE="+ddl.size()+" COPIED_LINKS="+changes.stream().filter(r->"copy_first_link".equals(r.get("status"))).count());
                System.out.println("MANUAL_REVIEW_ROWS="+changes.stream().filter(r->r.get("status").toString().startsWith("manual_") || !((List<?>)r.get("other_links")).isEmpty()).count());
                System.out.println("BACKUP_AND_REPORT="+output);
            } finally { try(var s=c.createStatement()){s.execute("DO RELEASE_LOCK('freshfruit:supplier-documents:v1')");} }
        } catch(SQLException e) {
            // Khong in thong tin ket noi/loi co the chua gia tri nhay cam.
            throw new IllegalStateException("SQL failed: state="+e.getSQLState()+" code="+e.getErrorCode());
        }
    }
}
