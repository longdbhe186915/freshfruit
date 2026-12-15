'use strict';
/*
 * Giờ mở cửa (templates/shop-owner/config/cau-hinh-ban-hang.html).
 * LUỒNG: GET /api/quan-tri/cau-hinh/gio-mo-cua để đổ giờ hiện tại; PUT cùng đường dẫn khi bấm Lưu.
 * Body gửi: {gio_mo, gio_dong} dạng HH:mm. Riêng 00:00–00:00 là nhận đơn 24/24.
 * trả {gio_mo, gio_dong} đã ghi → JS vẽ lại bằng số server.
 */
(() => {
    async function tai() {
        try {
            ve(await BO.get('/api/quan-tri/cau-hinh/gio-mo-cua'));
        } catch (e) {
            BO.app.innerHTML = `<div class="empty-state"><p role="alert">${esc(e.message)}</p></div>`;
        }
    }

    function ve(gio) {
        BO.app.innerHTML = `<form class="card" id="hoursForm" novalidate>
            <div class="card-header"><h3>Giờ mở cửa</h3></div>
            <div class="card-body">
                <label class="check-row"><input type="checkbox" id="allDay" ${gio.gio_mo === '00:00' && gio.gio_dong === '00:00' ? 'checked' : ''}> Nhận đơn 24/24 hằng ngày</label>
                <div class="form-grid">
                    ${BO.input('gio_mo', 'Giờ mở cửa', { type: 'time', value: gio.gio_mo, attrs: 'required',
                        hint: 'Từ giờ này khách bắt đầu đặt được đơn.' })}
                    ${BO.input('gio_dong', 'Giờ đóng cửa', { type: 'time', value: gio.gio_dong, attrs: 'required',
                        hint: 'Từ giờ này khách vẫn sửa được giỏ hàng nhưng không đặt được đơn.' })}
                </div>
                <p class="small muted mt-16">Giờ Việt Nam. Đơn online đã đặt trong giờ vẫn thanh toán được tới hết hạn giữ đơn.</p>
            </div>
            <div class="modal-footer"><button class="btn btn-primary" type="submit">Lưu giờ mở cửa</button></div>
        </form>`;

        const form = $('#hoursForm', BO.app);
        const allDay = $('#allDay', form);
        const syncHours = () => {
            ['gio_mo', 'gio_dong'].forEach((name) => {
                const input = form.elements.namedItem(name);
                input.disabled = allDay.checked;
                input.required = !allDay.checked;
            });
        };
        allDay.addEventListener('change', syncHours);
        syncHours();
        form.onsubmit = async (e) => {
            e.preventDefault();
            BO.clearErrors(form);
            if (!BO.validate(form)) return;
            const values = Object.fromEntries(new FormData(form));
            if (allDay.checked) values.gio_mo = values.gio_dong = '00:00';
            const button = $('button[type="submit"]', form);
            if (!allDay.checked && values.gio_mo >= values.gio_dong) {
                BO.fieldError(form, 'gio_dong', 'Giờ đóng cửa phải sau giờ mở cửa.');
                return;
            }
            button.disabled = true;
            try {
                ve(await BO.send('/api/quan-tri/cau-hinh/gio-mo-cua', { gio_mo: values.gio_mo, gio_dong: values.gio_dong }, 'PUT'));
                toast('Đã lưu giờ mở cửa.');
            } catch (err) {
                BO.serverError(form, err, button.parentElement);
                button.disabled = false;
            }
        };
    }

    tai();
})();
