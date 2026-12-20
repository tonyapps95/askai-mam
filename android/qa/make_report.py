#!/usr/bin/env python3
"""Tạo file Excel báo cáo test + cập nhật dữ liệu cho trang tổng quan.

Dùng:  python3 qa/make_report.py 2026-12-21
Đọc:   qa/issues.json (mọi vấn đề qua các lần chạy), qa/runs.json (nhật ký các lần chạy)
Ghi:   qa/reports/<ngày>.xlsx, qa/reports/latest.xlsx, dashboard/data.json (mục "qa")
"""
import json, sys, shutil, datetime, os
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
from openpyxl.worksheet.datavalidation import DataValidation

QA = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(QA))
day = sys.argv[1] if len(sys.argv) > 1 else datetime.date.today().isoformat()
fbp = os.path.join(QA, 'feedback', 'feedback.json')
fb = json.load(open(fbp, encoding='utf-8')) if os.path.exists(fbp) else []
issues = json.load(open(os.path.join(QA, 'issues.json'), encoding='utf-8'))
runs = json.load(open(os.path.join(QA, 'runs.json'), encoding='utf-8'))
SEV = {'Cao': 0, 'Vừa': 1, 'Thấp': 2}
REPO = 'https://github.com/tonyapps95/askai-mam/blob/main/android/qa/'

wb = Workbook()
ws = wb.active
ws.title = 'Vấn đề'
cols = [('Mã', 8), ('Mới?', 7), ('Mức độ', 9), ('Màn hình', 16), ('Vai người dùng', 18), ('Vấn đề', 40),
        ('Chi tiết', 50), ('Cách tái hiện', 40), ('Đề xuất sửa', 40), ('Ảnh chụp', 16),
        ('Phát hiện', 11), ('Thấy lần cuối', 12), ('Trạng thái', 12), ('Anh duyệt', 12), ('Ghi chú của anh', 30)]
head = PatternFill('solid', fgColor='FF7A59')
thin = Side(style='thin', color='F3D9CC')
for i, (c, w) in enumerate(cols, 1):
    cell = ws.cell(row=1, column=i, value=c)
    cell.font = Font(bold=True, color='FFFFFF'); cell.fill = head
    cell.alignment = Alignment(vertical='center', wrap_text=True)
    ws.column_dimensions[cell.column_letter].width = w
ws.row_dimensions[1].height = 28
ws.freeze_panes = 'A2'
fills = {'Cao': 'FFE1E1', 'Vừa': 'FFF3D6', 'Thấp': 'EEF6EE'}
openi = [x for x in issues if x.get('status') != 'Đã sửa']
openi.sort(key=lambda x: (SEV.get(x.get('severity'), 3), x['id']))
for r, x in enumerate(openi, 2):
    vals = [x['id'], '🆕' if x.get('found') == day else '', x.get('severity'), x.get('screen'), x.get('persona'),
            x.get('title'), x.get('detail'), x.get('steps'), x.get('suggestion'),
            'Xem ảnh' if x.get('shot') else '', x.get('found'), x.get('last_seen'), x.get('status', 'Mới'),
            x.get('decision', ''), x.get('note', '')]
    for c, v in enumerate(vals, 1):
        cell = ws.cell(row=r, column=c, value=v)
        cell.alignment = Alignment(vertical='top', wrap_text=True)
        cell.border = Border(bottom=thin)
    ws.cell(row=r, column=3).fill = PatternFill('solid', fgColor=fills.get(x.get('severity'), 'FFFFFF'))
    if x.get('shot'):
        link = ws.cell(row=r, column=10); link.hyperlink = REPO + x['shot']; link.font = Font(color='1D5FB8', underline='single')
dv = DataValidation(type='list', formula1='"Sửa,Bỏ qua,Để sau"', allow_blank=True)
ws.add_data_validation(dv); dv.add(f'N2:N{max(2, len(openi) + 1)}')
ws.auto_filter.ref = f'A1:O{max(2, len(openi) + 1)}'

wk = wb.create_sheet('Feedback (Karen)')
kcols = [('Mã', 8), ('Mới?', 7), ('Ưu tiên', 9), ('Loại', 14), ('Feedback (ẩn danh)', 50), ('Số người', 9), ('Nguồn', 16),
         ('Karen đánh giá', 13), ('Lý do', 36), ('Ellen kiểm', 36), ('Trạng thái', 14), ('Anh duyệt', 12)]
for i, (c, w) in enumerate(kcols, 1):
    cell = wk.cell(row=1, column=i, value=c); cell.font = Font(bold=True, color='FFFFFF'); cell.fill = PatternFill('solid', fgColor='00A86B')
    cell.alignment = Alignment(vertical='center', wrap_text=True); wk.column_dimensions[cell.column_letter].width = w
wk.freeze_panes = 'A2'
VER = {'Hợp lý': 0, 'Chưa rõ': 1, 'Không hợp lý': 2}
fbs = sorted(fb, key=lambda x: (VER.get(x.get('verdict'), 3), SEV.get(x.get('priority'), 3), x['id']))
for r, x in enumerate(fbs, 2):
    vals = [x['id'], '🆕' if x.get('date') == day else '', x.get('priority'), x.get('type'), x.get('quote'), x.get('count', 1),
            ', '.join(x.get('sources', [])), x.get('verdict'), x.get('reason'), x.get('ellen'), x.get('status'), x.get('decision', '')]
    for c, v in enumerate(vals, 1):
        wk.cell(row=r, column=c, value=v).alignment = Alignment(vertical='top', wrap_text=True)
    wk.cell(row=r, column=3).fill = PatternFill('solid', fgColor=fills.get(x.get('priority'), 'FFFFFF'))
dk = DataValidation(type='list', formula1='"Sửa,Bỏ qua,Để sau"', allow_blank=True)
wk.add_data_validation(dk); dk.add(f'L2:L{max(2, len(fbs) + 1)}')

w2 = wb.create_sheet('Các lần chạy')
for i, (c, w) in enumerate([('Ngày', 12), ('Agent', 9), ('Vai người dùng', 22), ('Kịch bản', 50), ('Số bước', 9), ('Vấn đề mới', 11), ('Tóm tắt', 60)], 1):
    cell = w2.cell(row=1, column=i, value=c); cell.font = Font(bold=True, color='FFFFFF'); cell.fill = head
    w2.column_dimensions[cell.column_letter].width = w
for r, x in enumerate(reversed(runs), 2):
    for c, v in enumerate([x.get('date'), x.get('agent', 'Ellen'), x.get('persona'), ', '.join(x.get('scenarios', [])), x.get('steps'), x.get('new_issues'), x.get('summary')], 1):
        w2.cell(row=r, column=c, value=v).alignment = Alignment(vertical='top', wrap_text=True)

w3 = wb.create_sheet('Hướng dẫn')
for r, t in enumerate([
    'Cách duyệt:',
    'Trang "Feedback (Karen)": ý kiến người dùng thật Karen đã lọc; cột "Ellen kiểm" cho biết có tái hiện được trên app không.',
    '1. Ở trang "Vấn đề", cột "Anh duyệt" chọn: Sửa / Bỏ qua / Để sau (có danh sách thả xuống).',
    '2. Ghi thêm ý ở cột "Ghi chú của anh" nếu cần.',
    '3. Gửi lại file cho Claude (hoặc duyệt thẳng trên trang tổng quan), Claude sẽ sửa các mục "Sửa".',
    'Mức độ: Cao = hỏng chức năng / treo / mất dữ liệu; Vừa = khó dùng, sai chữ, lệch giao diện; Thấp = góp ý nhỏ.',
    '🆕 = mới phát hiện trong lần chạy này.'], 1):
    w3.cell(row=r, column=1, value=t)
w3.column_dimensions['A'].width = 110

out = os.path.join(QA, 'reports', f'{day}.xlsx')
os.makedirs(os.path.dirname(out), exist_ok=True)
wb.save(out)
shutil.copy(out, os.path.join(QA, 'reports', 'latest.xlsx'))

# Cập nhật phần "qa" của dữ liệu trang tổng quan
dpath = os.path.join(ROOT, 'dashboard', 'data.json')
if os.path.exists(dpath):
    d = json.load(open(dpath, encoding='utf-8'))
    d['fb'] = {'items': fb, 'updated': day}
    d['qa'] = {'issues': issues, 'runs': runs[-20:], 'report': f'android/qa/reports/{day}.xlsx', 'updated': day}
    json.dump(d, open(dpath, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('wrote', out, len(openi), 'open issues')
