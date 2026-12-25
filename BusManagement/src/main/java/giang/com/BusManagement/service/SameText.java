package giang.com.BusManagement.service;

import java.text.Normalizer;
import java.util.Collection;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/**
 * Lỗi #52 — "hai ô chữ này có phải cùng một giá trị không": bỏ khoảng trắng thừa (đầu, cuối, gõ hai lần), không phân biệt
 * hoa thường. Dùng chung cho biển số xe, tên bến và số bằng lái, để ba màn không so theo ba cách.
 *
 * <p>So ở Java thay vì để câu SQL so: bảng mã của DB (utf8mb4_0900_ai_ci) bỏ cả dấu, nên "Bến Đá" và "Bến Da" bị coi là
 * một. Các bảng này chỉ vài chục dòng.
 *
 * <p>Đây là hàng rào ở tầng service, không phải ràng buộc unique của DB (chủ dự án chốt 2026-12-26: DB thật đang có 8 cặp
 * bằng lái trùng). Hai người cùng bấm Lưu một giá trị trong cùng một khoảnh khắc thì vẫn lọt.
 */
final class SameText {

    private SameText() {
    }

    /** "  29a-001.14 " → "29a-001.14"; null hay toàn khoảng trắng → "". */
    static String key(String text) {
        if (text == null) {
            return "";
        }
        return Normalizer.normalize(text, Normalizer.Form.NFC).replaceAll("[\\s\\u00A0]+", " ").strip()
                .toLowerCase(Locale.ROOT);
    }

    /**
     * Bản ghi đang giữ giá trị {@code wanted}. Trống khi không ai giữ, khi ô để trống, và khi giá trị KHÔNG ĐỔI so với
     * {@code current} — bản ghi đang trùng sẵn vẫn sửa được các ô khác.
     *
     * @param current giá trị đang lưu của bản ghi đang sửa; null khi tạo mới
     */
    static <T> Optional<T> holderOf(String wanted, String current, Collection<T> records, Function<T, String> value) {
        String key = key(wanted);
        if (key.isEmpty() || key.equals(key(current))) {
            return Optional.empty();
        }
        return records.stream().filter(other -> key.equals(key(value.apply(other)))).findFirst();
    }
}
