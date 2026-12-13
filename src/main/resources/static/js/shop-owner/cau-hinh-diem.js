'use strict';
/*
 * Quy tắc điểm thưởng (templates/shop-owner/catalog/cau-hinh-diem.html).
 * LUỒNG: GET /api/quan-tri/quy-tac-diem để đổ số hiện tại; PUT cùng đường dẫn khi bấm Lưu.
 * Body gửi: {diem_moi_vnd, vnd_moi_diem, tran_phan_tram} (đồng và %).
 * Server trả lại giá trị đã ghi → JS vẽ lại bằng số server, không tự tính.
 */
(() => {
    let rule = null;
    let customers = [];
    let searchTimer;
    let customerRequest = 0;

    async function tai() {
        try {
            const r = await BO.get('/api/quan-tri/quy-tac-diem');
            rule = { diem_moi_vnd: r.diemMoiVnd, vnd_moi_diem: r.vndMoiDiem, tran_phan_tram: r.tranPhanTram };
            ve();
        } catch (e) {
            BO.app.innerHTML = `<div class="empty-state"><p role="alert">${esc(e.message)}</p></div>`;
        }
    }

    function ve() {
        BO.app.innerHTML = `<form class="card" id="ruleForm" novalidate>
            <div class="card-header"><h3>Ba con số quyết định ví điểm</h3></div>
            <div class="card-body">
                <div class="form-grid">
                    ${BO.input('diem_moi_vnd', 'Số tiền hàng để được 1 điểm (đồng)', {
                        type: 'number', value: rule.diem_moi_vnd, attrs: 'min="1" step="1000" required',
                        hint: 'Ví dụ 10.000: đơn 200.000đ được 20 điểm.' })}
                    ${BO.input('vnd_moi_diem', '1 điểm trừ được (đồng)', {
                        type: 'number', value: rule.vnd_moi_diem, attrs: 'min="1" step="100" required',
                        hint: 'Ví dụ 100: 20 điểm trừ 2.000đ khi thanh toán.' })}
                    ${BO.input('tran_phan_tram', 'Trần trừ điểm (% giá trị hàng)', {
                        type: 'number', value: rule.tran_phan_tram, attrs: 'min="0" max="100" step="1" required',
                        hint: 'Tối đa 100%. Ví dụ 50: đơn 200.000đ chỉ trừ được tối đa 100.000đ bằng điểm.' })}
                </div>
                <p class="small muted mt-16">Thay đổi áp dụng ngay cho lần tính tiền tiếp theo; đơn đã đặt giữ nguyên điểm đã dùng.</p>
            </div>
            <div class="modal-footer"><button class="btn btn-primary" type="submit">Lưu quy tắc</button></div>
        </form>
        <section class="card mt-24" aria-labelledby="adjustTitle">
            <div class="card-header"><h3 id="adjustTitle">Điều chỉnh điểm thành viên</h3></div>
            <div class="card-body">
                <div class="form-grid">
                    ${BO.input('tu_khoa', 'Tìm khách hàng', { type: 'search', attrs: 'maxlength="100"',
                        hint: 'Tìm theo tên, email hoặc số điện thoại.' })}
                    ${BO.field('khach_id', 'Khách hàng', '<select class="select" id="f-khach_id" name="khach_id" required><option value="">Đang tải khách hàng...</option></select>')}
                </div>
                <p class="small muted mt-16" id="customerBalance">Chọn khách hàng để xem số dư điểm.</p>
                <form id="adjustForm" novalidate>
                    <div class="form-grid">
                        ${BO.select('huong', 'Thao tác', [['cong', 'Cộng điểm'], ['tru', 'Trừ điểm']], 'cong', { attrs: 'required' })}
                        ${BO.input('diem', 'Số điểm', { type: 'number', attrs: 'min="1" max="2147483647" step="1" required' })}
                    </div>
                    <div class="modal-footer">
                        <button class="btn btn-primary" type="submit">Cập nhật điểm</button>
                    </div>
                </form>
                <p class="small muted">Điểm được ghi vào lịch sử điều chỉnh; không thể trừ vượt số dư hiện có.</p>
            </div>
        </section>`;

        const form = $('#ruleForm', BO.app);
        form.onsubmit = async (e) => {
            e.preventDefault();
            BO.clearErrors(form);
            if (!BO.validate(form)) return;
            const values = Object.fromEntries(new FormData(form));
            const button = $('button[type="submit"]', form);
            button.disabled = true;
            try {
                const r = await BO.send('/api/quan-tri/quy-tac-diem', {
                    diem_moi_vnd: Number(values.diem_moi_vnd),
                    vnd_moi_diem: Number(values.vnd_moi_diem),
                    tran_phan_tram: Number(values.tran_phan_tram)
                }, 'PUT');
                rule = { diem_moi_vnd: r.diemMoiVnd, vnd_moi_diem: r.vndMoiDiem, tran_phan_tram: r.tranPhanTram };
                ve();
                toast('Đã lưu quy tắc điểm.');
            } catch (err) {
                BO.serverError(form, err, button.parentElement);
                button.disabled = false;
            }
        };

        const search = $('#f-tu_khoa', BO.app);
        const customer = $('#f-khach_id', BO.app);
        const showBalance = () => {
            const selected = customers.find((c) => String(c.id) === customer.value);
            $('#customerBalance', BO.app).textContent = selected
                ? `Số dư hiện tại: ${num(selected.soDu)} điểm.`
                : 'Chọn khách hàng để xem số dư điểm.';
        };
        const loadCustomers = async () => {
            const request = ++customerRequest;
            try {
                const result = await BO.get(`/api/quan-tri/diem/khach?tuKhoa=${encodeURIComponent(search.value.trim())}`);
                if (request !== customerRequest) return;
                customers = result;
                customer.innerHTML = '<option value="">Chọn khách hàng</option>' + customers.map((c) =>
                    `<option value="${c.id}">${esc(c.hoTen)} · ${esc(c.email)} · ${num(c.soDu)} điểm</option>`).join('');
                showBalance();
            } catch (e) {
                if (request !== customerRequest) return;
                customer.innerHTML = '<option value="">Không tải được khách hàng</option>';
                showBalance();
                toast(e.message, 'error');
            }
        };
        search.addEventListener('input', () => {
            clearTimeout(searchTimer);
            searchTimer = setTimeout(loadCustomers, 250);
        });
        customer.addEventListener('change', showBalance);
        loadCustomers();

        const adjustForm = $('#adjustForm', BO.app);
        adjustForm.addEventListener('submit', async (e) => {
            e.preventDefault();
            BO.clearErrors(adjustForm);
            if (!BO.validate(adjustForm)) return;
            const id = Number(customer.value);
            const values = Object.fromEntries(new FormData(adjustForm));
            const delta = Number(values.diem) * (values.huong === 'tru' ? -1 : 1);
            const button = $('button[type="submit"]', adjustForm);
            button.disabled = true;
            try {
                const result = await BO.send(`/api/quan-tri/diem/khach/${id}/dieu-chinh`, { diem: delta });
                const selected = customers.find((c) => c.id === id);
                if (selected) {
                    selected.soDu = result.soDu;
                    customer.options[customer.selectedIndex].textContent =
                        `${selected.hoTen} · ${selected.email} · ${num(selected.soDu)} điểm`;
                }
                $('#f-diem', adjustForm).value = '';
                showBalance();
                toast('Đã cập nhật điểm thành viên.');
            } catch (err) {
                BO.serverError(adjustForm, err, button.parentElement);
            } finally {
                button.disabled = false;
            }
        });
    }

    tai();
})();
