'use strict';
/*
 * Quy tắc điểm thưởng (templates/shop-owner/catalog/cau-hinh-diem.html).
 * LUỒNG: GET/PUT quy tắc điểm; GET danh sách khách phân trang; POST điều chỉnh điểm theo từng dòng.
 * Dữ liệu trả về và số dư sau điều chỉnh đều lấy từ server.
 */
(() => {
    if (document.body.dataset.page !== 'owner-cau-hinh-diem') return;

    let rule = null;
    let page = Math.max(Number(BO.params().get('trang')) || 1, 1);
    let searchTimer;
    const SIZE = 10;

    async function loadRule() {
        try {
            const result = await BO.get('/api/quan-tri/quy-tac-diem');
            rule = {
                diem_moi_vnd: result.diemMoiVnd,
                vnd_moi_diem: result.vndMoiDiem,
                tran_phan_tram: result.tranPhanTram,
                hang_thanh_vien: result.hangThanhVien
            };
            renderRule();
        } catch (e) {
            BO.app.innerHTML = `<div class="empty-state"><p role="alert">${esc(e.message)}</p></div>`;
        }
    }

    function renderRule() {
        BO.app.innerHTML = `<form class="card" id="ruleForm" novalidate>
            <div class="card-header"><h3>Quy tắc điểm và hạng thành viên</h3></div>
            <div class="card-body">
                <div class="form-grid">
                    ${BO.input('diem_moi_vnd', 'Số tiền hàng để được 1 điểm (đồng)', {
                        type: 'number', value: rule.diem_moi_vnd, attrs: 'min="1000" step="1000" required' })}
                    ${BO.input('vnd_moi_diem', '1 điểm trừ được (đồng)', {
                        type: 'number', value: rule.vnd_moi_diem, attrs: 'min="100" step="100" required' })}
                    ${BO.input('tran_phan_tram', 'Trần trừ điểm (% giá trị hàng)', {
                        type: 'number', value: rule.tran_phan_tram, attrs: 'min="0" max="100" step="1" required' })}
                </div>
                <h4 class="mt-24">Hạng và hệ số tích điểm</h4>
                <p class="small muted">Điểm xét hạng lấy từ điểm tích lũy trên đơn đã hoàn tất, trừ điểm bị thu hồi khi đơn được hoàn. Hệ số từ x0,01 đến x10; hạng mới áp dụng từ lần tích điểm tiếp theo.</p>
                <div class="form-grid">
                    ${rule.hang_thanh_vien.map((tier) => `
                        ${BO.input(`diem_${tier.ma}`, `${tier.ten}: điểm xét hạng tối thiểu`, {
                            type: 'number', value: tier.diemToiThieu,
                            attrs: tier.ma === 'member'
                                ? 'min="0" max="0" step="1" readonly'
                                : 'min="1" max="9007199254740991" step="1" required' })}
                        ${BO.input(`he_so_${tier.ma}`, `Hệ số tích điểm hạng ${tier.ten}`, {
                            type: 'number', value: tier.heSo, attrs: 'min="0.01" max="10" step="0.01" required' })}
                    `).join('')}
                </div>
                <p class="small muted mt-16">Ngưỡng phải tăng theo thứ tự Thành viên, Bạc, Vàng, Kim Cương. Thay đổi ngưỡng đánh giá lại hạng hiện tại; giao dịch điểm cũ không thay đổi.</p>
                <p class="small muted mt-16">Thay đổi quy tắc điểm áp dụng cho giao dịch tương lai; đơn đã đặt giữ nguyên điểm đã dùng.</p>
            </div>
            <div class="modal-footer"><button class="btn btn-primary" type="submit">Lưu quy tắc</button></div>
        </form>
        <section class="mt-24" aria-labelledby="customerPointsTitle">
            <div class="page-head">
                <div><h2 id="customerPointsTitle">Điểm khách hàng</h2><p>Tra cứu số dư và điều chỉnh điểm trực tiếp trên từng dòng.</p></div>
            </div>
            <div id="customerPoints"></div>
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
                const result = await BO.send('/api/quan-tri/quy-tac-diem', {
                    diem_moi_vnd: Number(values.diem_moi_vnd),
                    vnd_moi_diem: Number(values.vnd_moi_diem),
                    tran_phan_tram: Number(values.tran_phan_tram),
                    hang_thanh_vien: rule.hang_thanh_vien.map((tier) => ({
                        ma: tier.ma,
                        diem_toi_thieu: tier.ma === 'member' ? 0 : Number(values[`diem_${tier.ma}`]),
                        he_so: Number(values[`he_so_${tier.ma}`])
                    }))
                }, 'PUT');
                rule = {
                    diem_moi_vnd: result.diemMoiVnd,
                    vnd_moi_diem: result.vndMoiDiem,
                    tran_phan_tram: result.tranPhanTram,
                    hang_thanh_vien: result.hangThanhVien
                };
                renderRule();
                toast('Đã lưu quy tắc điểm.');
            } catch (err) {
                BO.serverError(form, err, button.parentElement);
            } finally {
                button.disabled = false;
            }
        };

        loadCustomers();
    }

    function renderCustomers(data) {
        const host = $('#customerPoints', BO.app);
        const rows = data.data.map((customer) => `<tr>
            <td>${esc(customer.hoTen)}</td>
            <td>${esc(customer.email)}</td>
            <td>${esc(customer.soDienThoai)}</td>
            <td>${num(customer.soDu)} điểm</td>
            <td class="cell-actions">
                <button class="btn btn-outline btn-sm" type="button" data-act="cong" data-id="${customer.id}" data-name="${esc(customer.hoTen)}">Cộng điểm</button>
                <button class="btn btn-outline btn-sm" type="button" data-act="tru" data-id="${customer.id}" data-name="${esc(customer.hoTen)}">Trừ điểm</button>
            </td>
        </tr>`).join('');
        host.innerHTML = `<div class="toolbar">
            ${BO.search('tuKhoa', 'Tìm theo tên, email hoặc số điện thoại')}
            <span class="spacer"></span><span class="muted small">${num(data.meta.tong)} khách hàng</span>
        </div>
        <div class="card"><div class="table-wrap"><table class="data-table">
            <thead><tr><th>Khách hàng</th><th>Email</th><th>Số điện thoại</th><th>Số dư</th><th>Thao tác</th></tr></thead>
            <tbody>${rows || '<tr><td colspan="5" class="empty-state">Không có khách hàng phù hợp.</td></tr>'}</tbody>
        </table></div><div class="pagination"></div></div>`;

        const search = $('[name="tuKhoa"]', host);
        search.value = BO.params().get('tuKhoa') || '';
        search.addEventListener('input', () => {
            clearTimeout(searchTimer);
            searchTimer = setTimeout(() => {
                page = 1;
                BO.setParam('tuKhoa', search.value.trim());
                BO.setParam('trang', '');
                loadCustomers();
            }, 250);
        });
        renderPagination($('.pagination', host), data.meta.trang,
            Math.ceil(data.meta.tong / data.meta.kichThuoc), (nextPage) => {
                page = nextPage;
                BO.setParam('trang', page > 1 ? String(page) : '');
                loadCustomers();
            });
        BO.on(host, {
            cong: (id, button) => adjustPoints(id, button.dataset.name, 1),
            tru: (id, button) => adjustPoints(id, button.dataset.name, -1)
        });
    }

    async function loadCustomers() {
        const host = $('#customerPoints', BO.app);
        if (!host) return;
        const query = BO.params().get('tuKhoa') || '';
        const seq = BO.clear(host, '<div class="empty-state">Đang tải...</div>');
        try {
            const data = await BO.get(`/api/quan-tri/diem/khach?tuKhoa=${encodeURIComponent(query)}&trang=${page}&kichThuoc=${SIZE}`);
            if (seq === host.boSeq) renderCustomers(data);
        } catch (e) {
            if (seq !== host.boSeq) return;
            host.innerHTML = `<div class="empty-state"><p role="alert">${esc(e.message)}</p>
                <button class="btn btn-outline" type="button">Thử lại</button></div>`;
            $('button', host).onclick = loadCustomers;
        }
    }

    function adjustPoints(id, name, direction) {
        const subtract = direction < 0;
        BO.form(subtract ? 'Trừ điểm' : 'Cộng điểm',
            `<p>${esc(name)}${subtract ? ' đang có' : ' sẽ nhận'} số điểm đã nhập.</p>
             ${BO.input('diem', 'Số điểm', { type: 'number', attrs: 'min="1" max="2147483647" step="1" required' })}`,
            async (values) => {
                await BO.send(`/api/quan-tri/diem/khach/${id}/dieu-chinh`,
                    { diem: Number(values.diem) * direction });
                toast(subtract ? 'Đã trừ điểm khách hàng.' : 'Đã cộng điểm khách hàng.');
                await loadCustomers();
            }, { ok: subtract ? 'Trừ điểm' : 'Cộng điểm' });
    }

    loadRule();
})();
