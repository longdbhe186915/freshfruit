# Canh tác ZIP (4)

Chuyển controller, DTO, service và FarmRepository. Giữ giao dịch khi sửa mùa vụ, ghi nhận, duyệt và bàn giao. Tái dùng BO, layout, đăng nhập, CSRF và shop hiện hành. Test phân quyền, giao diện và truy vấn. Không thay schema.

CropSeasonService đối chiếu farm_records và procedure_stages. HarvestService kiểm tra sự cố khi duyệt trong transaction. Kiểm thử ngày chuyển giai đoạn, nhật ký cũ và các nhánh chặn duyệt.

Dùng lại CropSeasonRequest và create, khóa nhà kính theo thứ tự ID, ghi crop_cycles cùng transaction. Gợi ý mô tả chỉ ghi vào traits và suitable_conditions.

Dùng lại farm_records, harvest_proposals, handovers và lots. Không thay đổi schema. Kiểm tra quyền, CSRF, lô bị khóa, không công khai ghi chú nội bộ.

Khóa greenhouses và cultivation_procedures trước khi kiểm tra tham chiếu. Dùng crop_cycles theo dõi giống và quy trình đang dùng. Kiểm thử ràng buộc trạng thái, xóa, phân quyền và điều hướng.
