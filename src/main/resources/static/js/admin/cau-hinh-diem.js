'use strict';
/*
 * Quy tắc điểm thưởng (templates/admin/config/cau-hinh-diem.html).
 * LUỒNG: GET /api/quan-tri/quy-tac-diem để đổ số hiện tại; PUT cùng đường dẫn khi bấm Lưu.
 * Body gửi: {diem_moi_vnd, vnd_moi_diem, tran_phan_tram} (đồng và %).
 * Server trả lại giá trị đã ghi → JS vẽ lại bằng số server, không tự tính.
 */
(() => {
    let rule = null;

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
        </form>`;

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
    }

    tai();
})();
