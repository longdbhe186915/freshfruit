'use strict';
/*
 * Màn của nhân viên giao hàng: đơn được phân công, bắt đầu giao, ghi kết quả.
 * LUỒNG: GET /api/giao-hang; bắt đầu: POST /api/giao-hang/{id}/bat-dau;
 * ghi kết quả: POST /api/giao-hang/anh (tải ảnh, nhận url) rồi POST /api/giao-hang/{id}/hoan-tat {ket_qua, ly_do_that_bai, anh[], ghi_chu}.
 * Thành công cần ảnh bằng chứng, thất bại cần lý do: server từ chối nếu thiếu.
 */
(() => {
    const FAIL = { customer_absent: 'Khách vắng mặt', wrong_address: 'Sai địa chỉ', refused: 'Khách từ chối nhận', other: 'Lý do khác' };
    const STATE = { assigned: ['Chờ giao', 'warning'], in_transit: ['Đang giao', 'info'], failed: ['Giao thất bại', 'danger'] };
    let rows = [];

    async function load() {
        rows = await fetch('/api/giao-hang').then((r) => r.json());
        $('#ngocStats').innerHTML = '';
        $('#ngocContent').innerHTML = rows.length ? rows.map((s) => `<article class="card"><div class="card-body">
            <div class="row row-between"><strong>${esc(s.ma_van_don)} · ${esc(s.ma_don)}</strong>
                <span class="badge badge-${STATE[s.trang_thai][1]}">${STATE[s.trang_thai][0]}</span></div>
            <p>${esc(s.nguoi_nhan)} · <a href="tel:${esc(s.sdt)}">${esc(s.sdt)}</a><br>${esc(s.dia_chi)}, ${esc(s.ten_vung)}</p>
            <p class="small muted">Giao ngày ${fmtDate(s.ngay_giao)} · ${s.phuong_thuc === 'cod' ? `Thu COD <strong>${money(s.tong_tien)}</strong>` : 'Đã thanh toán online'}</p>
            <div class="row">${s.trang_thai === 'in_transit'
                ? `<button class="btn btn-primary" type="button" data-done="${s.id}">Giao thành công</button><button class="btn btn-danger" type="button" data-fail="${s.id}">Giao thất bại</button>`
                : `<button class="btn btn-primary" type="button" data-start="${s.id}">${s.trang_thai === 'failed' ? 'Giao lại' : 'Bắt đầu giao'}</button>`}</div>
            </div></article>`).join('') : '<div class="card empty-state">Chưa có đơn nào được phân công cho bạn.</div>';
    }

    const modal = (title, body, onSubmit) => {
        $('#ngocTitle').textContent = title;
        $('#ngocBody').innerHTML = `<form id="ngocForm" novalidate>${body}<div class="row mt-16"><button class="btn btn-primary" type="submit">Xác nhận</button></div></form>`;
        $('#ngocForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
                await onSubmit($('#ngocForm'));
                closeModalFrom($('#ngocForm'));
                toast('Đã ghi kết quả');
            } catch (err) {
                toast(err.message, 'error');
            }
            load();
        });
        openModal('ngocModal');
    };

    // Tải từng ảnh lên server (multipart có CSRF), nhận lại đường dẫn để gửi kèm kết quả.
    async function upload(file) {
        const token = document.querySelector('meta[name="_csrf"]')?.content;
        const header = document.querySelector('meta[name="_csrf_header"]')?.content;
        const body = new FormData();
        body.append('file', file);
        const res = await fetch('/api/giao-hang/anh', { method: 'POST', headers: token ? { [header]: token } : {}, body });
        const data = await res.json();
        if (!res.ok) throw new Error(data.message || 'Không tải được ảnh');
        return data.url;
    }

    document.addEventListener('click', async (e) => {
        const start = e.target.closest('[data-start]');
        const done = e.target.closest('[data-done]');
        const fail = e.target.closest('[data-fail]');
        if (start) {
            try { await postJson(`/api/giao-hang/${start.dataset.start}/bat-dau`); } catch (err) { toast(err.message, 'error'); }
            load();
        } else if (done) {
            modal('Giao thành công', `<div class="field"><label for="proof">Ảnh bằng chứng giao hàng</label>
                <input class="input" id="proof" type="file" accept="image/jpeg,image/png,image/webp" multiple required></div>
                <div class="field"><label for="note">Ghi chú</label><input class="input" id="note" maxlength="500"></div>`,
            async (form) => {
                const files = Array.from($('#proof', form).files);
                if (!files.length) throw new Error('Cần ít nhất một ảnh bằng chứng.');
                const anh = [];
                for (const f of files) anh.push(await upload(f));
                await postJson(`/api/giao-hang/${done.dataset.done}/hoan-tat`, { ket_qua: 'success', anh, ghi_chu: $('#note', form).value.trim() || null });
            });
        } else if (fail) {
            modal('Giao thất bại', `<div class="field"><label for="why">Lý do</label><select class="select" id="why">
                ${Object.entries(FAIL).map(([k, v]) => `<option value="${k}">${v}</option>`).join('')}</select></div>
                <div class="field"><label for="note">Ghi chú</label><input class="input" id="note" maxlength="500"></div>`,
            (form) => postJson(`/api/giao-hang/${fail.dataset.fail}/hoan-tat`, { ket_qua: 'failed', ly_do_that_bai: $('#why', form).value, ghi_chu: $('#note', form).value.trim() || null }));
        }
    });

    load();
})();
