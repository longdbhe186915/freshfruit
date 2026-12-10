'use strict';
/*
 * Màn hoàn hàng: chọn phiếu xuất -> GET phiếu -> nhập số thực nhận / đạt -> POST /phieu-kho/hoan-ve.
 */
(() => {
    let slipId = BO.params().get('phieu') || '';

    function start(slips) {
        BO.app.innerHTML = `<div class="toolbar"><select class="select" id="slip" aria-label="Phiếu xuất hoặc đơn">
            ${BO.options(slips.map((s) => [s.id, `${s.ma}, đơn ${s.ma_don}, ${BO.date(s.ngay)}`]), slipId, 'Chọn phiếu xuất hoặc đơn')}</select></div><div id="returnArea"></div>`;
        $('#slip').onchange = (e) => { slipId = e.target.value; BO.setParam('phieu', slipId); show(); };
        show();
    }

    function show() {
        const host = $('#returnArea');
        if (!slipId) { BO.clear(host, '<div class="card"><div class="empty-state">Chọn phiếu xuất để nhập hàng hoàn.</div></div>'); return; }
        BO.view(host, () => BO.get(`/api/quan-tri/phieu-kho/${encodeURIComponent(slipId)}`), (slip) => draw(host, slip));
    }

    function draw(host, slip) {
        const left = (d) => d.so_luong - (d.da_hoan || 0);
        const cell = (name, label, max) => `<div class="field" data-field="${name}"><input class="input cell-input" name="${name}" type="number" min="0" max="${max}" step="1" value="0" aria-label="${label}" required></div>`;
        host.innerHTML = `<form class="card" novalidate><div class="table-wrap"><table class="data-table">
            <thead><tr><th>SKU</th><th>Lô</th><th>Đã xuất</th><th>Đã hoàn</th><th>Thực nhận</th><th>Đạt chất lượng</th></tr></thead>
            <tbody>${slip.dong.map((d, i) => `<tr><td>${esc(d.sku)}</td><td>${esc(d.ma_lo)}</td><td>${BO.num(d.so_luong)}</td><td>${BO.num(d.da_hoan || 0)}</td>
                <td>${cell(`dong[${i}].so_luong_nhan`, `Thực nhận ${esc(d.sku)}`, left(d))}</td><td>${cell(`dong[${i}].so_luong_dat`, `Đạt ${esc(d.sku)}`, left(d))}</td></tr>`).join('')}</tbody></table></div>
            <div class="card-body">${BO.input('ghi_chu', 'Ghi chú chất lượng', { attrs: 'maxlength="255"' })}
                <p class="muted small">Hàng không đạt không được nhập lại tồn.</p>
                <button class="btn btn-primary" type="submit">Xác nhận hoàn hàng</button></div></form>`;
        const form = $('form', host);
        form.onsubmit = (e) => {
            e.preventDefault();
            const save = $('[type="submit"]', form);
            BO.clearErrors(form);
            if (!BO.validate(form)) return;
            const value = (name) => Number(form.elements[name].value);
            let ok = true;
            const lines = slip.dong.map((d, i) => {
                const received = value(`dong[${i}].so_luong_nhan`), passed = value(`dong[${i}].so_luong_dat`);
                if (passed > received) { BO.fieldError(form, `dong[${i}].so_luong_dat`, 'Đạt không được nhiều hơn thực nhận.'); ok = false; }
                return { sku_id: d.sku_id, lo_id: d.lo_id, so_luong_nhan: received, so_luong_dat: passed };
            });
            if (!ok) return;
            if (!lines.some((l) => l.so_luong_nhan > 0)) return BO.showError(save, 'Nhập số thực nhận cho ít nhất một dòng.');
            BO.confirm('Xác nhận hoàn hàng', 'Lập phiếu hoàn cho hàng đạt? Phiếu đã lập không sửa, không xóa được.', 'Lập phiếu hoàn', async () => {
                try {
                    await BO.send('/api/quan-tri/phieu-kho/hoan-ve', { phieu_xuat_id: slip.id, dong: lines, ghi_chu: form.elements.ghi_chu.value.trim() });
                } catch (err) {
                    // Lỗi theo dòng phải hiện ở bảng phía sau hộp thoại.
                    if (!err.data?.field || !BO.fieldError(form, err.data.field, err.message)) throw err;
                    return;
                }
                toast('Đã lập phiếu hoàn.');
                show();
            });
        };
    }

    BO.view(BO.app, () => BO.get('/api/quan-tri/phieu-kho?loai=xuat'), start);
})();
