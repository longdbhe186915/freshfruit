# Template spec

Mỗi feature một thư mục `.sdd/specs/feat-<ten>/`:

- `SPEC.md`: yêu cầu, khóa khi được duyệt.
- `PLAN.md`: cách làm (lớp, bảng, thứ tự).
- `TASKS.md`: việc nhỏ có checkbox, agent tích khi xong.
- `CHANGELOG.md`: ghi lại mỗi lần sửa spec sau khi khóa.

Chọn mức: **Ngắn** cho CRUD, trang hiển thị. **Đầy đủ** cho nghiệp vụ có tiền, tồn kho, nhiều bước (đặt đơn, IPN, nhả đơn). Đừng viết dài hơn mức cần.

## Mức ngắn

```markdown
# Feature: <Tên>
Status: Draft | Approved | Author: <tên> | Màn: <mã>

## User Story
As a <người dùng>, I want to <hành động> so that <lợi ích>.

## Acceptance Criteria
- WHEN <sự kiện> THE SYSTEM SHALL <kết quả>.
- WHEN <dữ liệu sai> THE SYSTEM SHALL <xử lý lỗi, mã HTTP>.

## Ghi chú
- API: <dòng trong docs/api/>
- Bảng: <đọc/ghi>
```

## Mức đầy đủ

```markdown
# Feature: <Tên>
Status: Draft | Approved | Author: <tên> | Reviewer: <tên> | Màn: <mã>

## 1. Bối cảnh
<2–3 câu: vì sao cần>

## 2. Acceptance Criteria
- WHEN ... THE SYSTEM SHALL ...
- WHILE <trạng thái> THE SYSTEM SHALL ...
- IF <bất thường> THEN THE SYSTEM SHALL ...

## 3. API
<tham chiếu docs/api/, mã lỗi>

## 4. Dữ liệu
<bảng đọc/ghi, câu cập nhật có điều kiện, số transaction>

## 5. Gọi sang người khác
<hàm trong shared_context.md>

## 6. Trường hợp biên
<bấm hai lần, hai người cùng lúc, hết giờ, ngoài giờ mở cửa>

## 7. Ngoài phạm vi
- ...

## 8. Câu hỏi còn mở
- Q1: ... — người trả lời: ...
```

## Checklist trước khi duyệt

- [ ] Mỗi acceptance criteria kiểm chứng được (ví dụ "trả HTTP 409"), không dùng từ mơ hồ như "nhanh", "phù hợp".
- [ ] Có cả nhánh lỗi và trường hợp biên.
- [ ] Tên trạng thái, bảng, trường khớp `shared_context.md` và DB.
- [ ] Không trái `.sdd/constraints/business.md`.
- [ ] Có mục "Ngoài phạm vi", không còn câu hỏi mở.

Prompt cho AI soát spec:

```text
Đọc .sdd/constitution.md, .sdd/constraints/business.md, .sdd/shared_context.md và <SPEC.md>.
Chấm theo checklist cuối .sdd/specs/_template.md, chỉ ra dòng chưa đạt và cách sửa. Không viết code.
```
