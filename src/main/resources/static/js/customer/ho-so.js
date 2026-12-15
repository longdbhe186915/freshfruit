'use strict';
/*
 * Màn hồ sơ (templates/customer/account/ho-so.html).
 * LUỒNG: GET /api/ho-so -> điền họ tên, SĐT, email.
 *        PATCH /api/ho-so {ho_ten, sdt} -> lưu thông tin (email không gửi).
 *        POST /api/mat-khau/doi {mat_khau_cu, mat_khau_moi, xac_nhan} -> đổi mật khẩu.
 *        GET /api/ho-so/dia-chi, GET /api/ho-so/danh-muc-dia-chi,
 *        POST/PATCH/DELETE /api/ho-so/dia-chi[/{id}], PATCH .../mac-dinh.
 */
(() => {
    const get = (url) => fetch(url).then((r) => (r.ok ? r.json() : Promise.reject(new Error('Không tải được dữ liệu.'))));
    const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

    let addresses = [];
    const openAddress = initAddressForm(loadAddresses);

    async function fillProfile() {
        const p = await get('/api/ho-so');
        $('#profileName').value = p.ho_ten || '';
        $('#profilePhone').value = p.sdt || '';
        $('#profileEmail').value = p.email || '';
    }

    function drawAddresses() {
        const host = $('#addrList');
        if (!addresses.length) {
            host.innerHTML = '<p class="muted">Chưa có địa chỉ.</p>';
            return;
        }
        host.innerHTML = `<div class="stack">${addresses.map((a) => `
            <div class="summary-list" data-addr-id="${a.id}">
                <div class="summary-row">
                    <span><strong>${esc(a.ten_nguoi_nhan)}</strong>${a.mac_dinh ? ' <span class="badge badge-info">Mặc định</span>' : ''}
                    <br><small class="muted">${esc(a.sdt)} · ${esc(a.ten_vung)}</small>
                    <br><small>${esc(a.dia_chi)}</small></span>
                    <span class="row row-wrap">
                        <button class="btn btn-outline btn-sm" type="button" data-addr-edit="${a.id}">Sửa</button>
                        ${a.mac_dinh ? '' : `<button class="btn btn-ghost btn-sm" type="button" data-addr-default="${a.id}">Đặt mặc định</button>`}
                    </span>
                </div>
            </div>`).join('')}</div>`;
    }

    async function loadAddresses() {
        addresses = await get('/api/ho-so/dia-chi');
        drawAddresses();
    }

    $('#profileSave').addEventListener('click', async () => {
        try {
            await postJson('/api/ho-so', { ho_ten: $('#profileName').value.trim(), sdt: $('#profilePhone').value.trim() }, 'PATCH');
            toast('Đã lưu thông tin cá nhân', 'success');
        } catch (err) {
            toast(err.message, 'error');
        }
    });

    $('#passwordSave').addEventListener('click', async () => {
        try {
            await postJson('/api/mat-khau/doi', {
                mat_khau_cu: $('#currentPassword').value,
                mat_khau_moi: $('#profileNewPassword').value,
                xac_nhan: $('#profileConfirmPassword').value
            });
            $('#currentPassword').value = '';
            $('#profileNewPassword').value = '';
            $('#profileConfirmPassword').value = '';
            toast('Đã đổi mật khẩu', 'success');
        } catch (err) {
            toast(err.message, 'error');
        }
    });

    $('#addrList').addEventListener('click', async (e) => {
        const edit = e.target.closest('[data-addr-edit]');
        if (edit) {
            openAddress(addresses.find((a) => String(a.id) === edit.dataset.addrEdit));
            return;
        }
        const def = e.target.closest('[data-addr-default]');
        try {
            if (def) {
                await postJson(`/api/ho-so/dia-chi/${def.dataset.addrDefault}/mac-dinh`, undefined, 'PATCH');
                await loadAddresses();
                toast('Đã đặt địa chỉ mặc định', 'success');
            }
        } catch (err) {
            toast(err.message, 'error');
        }
    });

    Promise.all([fillProfile(), loadAddresses()]).catch((err) => toast(err.message, 'error'));
})();
