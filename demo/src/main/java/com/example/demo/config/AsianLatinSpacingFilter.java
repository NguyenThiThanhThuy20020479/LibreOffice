package com.example.demo.config;

import com.sun.star.beans.UnknownPropertyException;
import com.sun.star.beans.XPropertySet;
import com.sun.star.chart.XAxisXSupplier;
import com.sun.star.chart.XAxisYSupplier;
import com.sun.star.chart.XAxisZSupplier;
import com.sun.star.chart.XChartDocument;
import com.sun.star.chart.XDiagram;
import com.sun.star.chart.XSecondAxisTitleSupplier;
import com.sun.star.chart.XTwoAxisXSupplier;
import com.sun.star.chart.XTwoAxisYSupplier;
import com.sun.star.container.XEnumeration;
import com.sun.star.container.XEnumerationAccess;
import com.sun.star.container.XIndexAccess;
import com.sun.star.drawing.XDrawPageSupplier;
import com.sun.star.drawing.XDrawPagesSupplier;
import com.sun.star.drawing.XMasterPagesSupplier;
import com.sun.star.drawing.XShape;
import com.sun.star.drawing.XShapes;
import com.sun.star.frame.XModel;
import com.sun.star.lang.IndexOutOfBoundsException;
import com.sun.star.lang.XComponent;
import com.sun.star.table.XCellRange;
import com.sun.star.table.XColumnRowRange;
import com.sun.star.text.XText;
import com.sun.star.uno.UnoRuntime;
import lombok.extern.slf4j.Slf4j;
import org.jodconverter.core.office.OfficeContext;
import org.jodconverter.local.filter.Filter;
import org.jodconverter.local.filter.FilterChain;

/**
 * JODConverter filter: bỏ khoảng trắng nhỏ mà LibreOffice tự chèn giữa chữ Á
 * (Nhật/Trung/Hàn) và chữ Latin/số khi convert PowerPoint sang PDF.
 *
 * <h2>Vấn đề</h2>
 * LibreOffice mặc định bật thuộc tính đoạn văn {@code ParaIsCharacterDistance}
 * (tùy chọn "Apply spacing between Asian and non-Asian text"), nên khi vẽ chữ nó
 * tự thêm một khoảng hở, ví dụ "PDF␣ファイル␣を␣API␣で変換".
 * PowerPoint không có tính năng này: không có tùy chọn trên giao diện, cũng không có
 * thuộc tính nào trong định dạng .ppt/.pptx, tức là luôn ở trạng thái "tắt".
 * Vì vậy PDF do LibreOffice xuất ra bị hở so với khi xem trong PowerPoint.
 *
 * <h2>Cách xử lý</h2>
 * Sau khi LibreOffice mở file và trước khi xuất PDF, filter duyệt toàn bộ tài liệu
 * và đặt {@code ParaIsCharacterDistance = false} ở mọi chỗ có chữ:
 * <ul>
 *   <li>slide thường và master slide;</li>
 *   <li>text box và placeholder, kể cả shape lồng trong group;</li>
 *   <li>từng ô của bảng;</li>
 *   <li>biểu đồ: tiêu đề, tiêu đề phụ, chú thích, trục, tên trục, nhãn dữ liệu,
 *       và shape vẽ thêm trên biểu đồ.</li>
 * </ul>
 * Filter chỉ sửa trên bản đang mở trong LibreOffice, không đụng tới file người dùng upload
 * và không xóa ký tự nào (dấu cách gõ tay vẫn giữ nguyên).
 *
 * <h2>Hiệu năng</h2>
 * Mỗi lệnh UNO là một lần gọi qua socket từ Java sang tiến trình LibreOffice, nên
 * filter được viết để gọi càng ít lệnh càng tốt:
 * <ul>
 *   <li>Đặt thuộc tính <b>một lần trên cả shape / ô bảng</b> (LibreOffice áp dụng cho mọi đoạn
 *       văn bên trong), chỉ duyệt từng đoạn văn khi đối tượng không nhận thuộc tính ở cấp đó.</li>
 *   <li><b>Không hỏi trước</b> đối tượng có thuộc tính hay không ({@code getPropertySetInfo} +
 *       {@code hasPropertyByName}) mà đặt luôn và bắt {@link UnknownPropertyException}.</li>
 * </ul>
 *
 * <h2>Lưu ý</h2>
 * Chỉ dùng cho file PowerPoint. File Word (.docx) có lưu cài đặt riêng
 * ({@code w:autoSpaceDE}/{@code w:autoSpaceDN}) nên không được tắt hết như thế này.
 *
 * <p>Mọi hàm {@code process*} đều trả về số đối tượng đã được tắt autospace
 * (shape, ô bảng, đoạn văn hoặc thành phần biểu đồ), chỉ dùng để ghi log debug.
 */
@Slf4j
public class AsianLatinSpacingFilter implements Filter {

    /**
     * Tên thuộc tính UNO (thuộc nhóm {@code com.sun.star.style.ParagraphPropertiesAsian}):
     * {@code true} thì LibreOffice chèn khoảng cách giữa chữ Á và chữ không phải Á.
     */
    private static final String PARA_IS_CHARACTER_DISTANCE = "ParaIsCharacterDistance";

    /** Loại shape của bảng trong Impress. */
    private static final String TABLE_SHAPE = "com.sun.star.drawing.TableShape";

    /** Loại shape của đối tượng nhúng (OLE): biểu đồ, công thức, bảng tính nhúng… */
    private static final String OLE2_SHAPE = "com.sun.star.drawing.OLE2Shape";

    // =====================================================================
    // Điểm vào
    // =====================================================================

    /**
     * Hàm JODConverter gọi sau khi LibreOffice đã mở file nguồn và trước khi xuất ra PDF.
     * <p>
     * Duyệt slide thường ({@link XDrawPagesSupplier}) và master slide ({@link XMasterPagesSupplier}),
     * vì chữ trên master (logo, footer, placeholder mặc định) cũng được in ra PDF.
     * Tài liệu không phải dạng trình chiếu (không có hai interface trên) sẽ được bỏ qua.
     * <p>
     * Cuối hàm <b>bắt buộc</b> gọi {@code chain.doFilter(...)} để chuyển cho filter kế tiếp
     * (mặc định là RefreshFilter của JODConverter); nếu không, quá trình convert sẽ dừng ở đây.
     *
     * @param context  ngữ cảnh kết nối tới tiến trình LibreOffice
     * @param document tài liệu đang được mở trong LibreOffice
     * @param chain    chuỗi filter còn lại
     */
    @Override
    public void doFilter(OfficeContext context, XComponent document, FilterChain chain) throws Exception {
        int count = 0;

        // Slide thường
        XDrawPagesSupplier pagesSupplier = UnoRuntime.queryInterface(XDrawPagesSupplier.class, document);
        if (pagesSupplier != null) {
            count += processPages(pagesSupplier.getDrawPages());
        }

        // Master slide
        XMasterPagesSupplier masterSupplier = UnoRuntime.queryInterface(XMasterPagesSupplier.class, document);
        if (masterSupplier != null) {
            count += processPages(masterSupplier.getMasterPages());
        }

        log.debug("AsianLatinSpacingFilter: đã tắt autospace cho {} đối tượng", count);
        chain.doFilter(context, document);
    }

    // =====================================================================
    // Duyệt trang và shape
    // =====================================================================

    /**
     * Duyệt danh sách trang (slide hoặc master slide) và xử lý các shape trên từng trang.
     * Mỗi trang trong Impress vừa là một trang vừa là một tập shape ({@link XShapes}).
     *
     * @param pages danh sách trang, truy cập theo chỉ số
     */
    private int processPages(XIndexAccess pages) throws Exception {
        int count = 0;
        for (int i = 0; i < pages.getCount(); i++) {
            XShapes shapes = UnoRuntime.queryInterface(XShapes.class, pages.getByIndex(i));
            count += processShapes(shapes);
        }
        return count;
    }

    /**
     * Duyệt từng shape trong một tập shape. Tập này có thể là một trang,
     * một group shape, hoặc trang vẽ bên trong biểu đồ.
     *
     * @param shapes tập shape; {@code null} thì bỏ qua
     */
    private int processShapes(XShapes shapes) throws Exception {
        if (shapes == null) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < shapes.getCount(); i++) {
            XShape shape = UnoRuntime.queryInterface(XShape.class, shapes.getByIndex(i));
            count += processShape(shape);
        }
        return count;
    }

    /**
     * Xác định loại shape rồi chuyển sang hàm xử lý phù hợp:
     * <ol>
     *   <li><b>Group shape</b>: cũng là {@link XShapes}, nên gọi đệ quy {@link #processShapes}
     *       để xử lý shape con (group có thể lồng nhiều cấp).</li>
     *   <li><b>Bảng</b>: chữ không nằm trên shape mà nằm trong từng ô, nên dùng {@link #processTable}.</li>
     *   <li><b>Đối tượng nhúng (OLE)</b>: biểu đồ có model riêng, nên dùng {@link #processOleObject}.</li>
     *   <li><b>Còn lại</b> (text box, placeholder, hình có chữ, ảnh…): dùng {@link #processTextOwner}
     *       để đặt thuộc tính một lần trên cả shape.</li>
     * </ol>
     * Group phải được kiểm tra trước vì group không có chữ riêng mà chỉ chứa shape con.
     *
     * @param shape shape cần xử lý; {@code null} thì bỏ qua
     */
    private int processShape(XShape shape) throws Exception {
        if (shape == null) {
            return 0;
        }

        XShapes group = UnoRuntime.queryInterface(XShapes.class, shape);
        if (group != null) {
            return processShapes(group);
        }

        String shapeType = shape.getShapeType();
        if (TABLE_SHAPE.equals(shapeType)) {
            return processTable(shape);
        }
        if (OLE2_SHAPE.equals(shapeType)) {
            return processOleObject(shape);
        }

        return processTextOwner(shape);
    }

    // =====================================================================
    // Chữ và bảng
    // =====================================================================

    /**
     * Tắt autospace cho toàn bộ chữ của một đối tượng chứa chữ (shape hoặc ô bảng).
     * <p>
     * <b>Cách nhanh (thường gặp):</b> đặt thuộc tính một lần trên chính đối tượng.
     * Với shape và ô bảng, thuộc tính đoạn văn đặt ở cấp này được LibreOffice áp dụng cho
     * mọi đoạn văn bên trong, nên chỉ tốn 1 lần gọi thay vì vài lần cho mỗi đoạn.
     * Shape không có chữ (ảnh, đường kẻ) cũng nhận thuộc tính này mà không gây ảnh hưởng gì.
     * <p>
     * <b>Cách dự phòng:</b> nếu đối tượng không nhận thuộc tính ở cấp đó
     * ({@link #disableSpacing} trả về 0), duyệt từng đoạn văn bằng {@link #processText}.
     *
     * @param textOwner shape hoặc ô bảng
     */
    private int processTextOwner(Object textOwner) throws Exception {
        int count = disableSpacing(textOwner);
        if (count > 0) {
            return count;
        }
        return processText(UnoRuntime.queryInterface(XText.class, textOwner));
    }

    /**
     * Tắt autospace cho từng đoạn văn của một khối chữ.
     * Chỉ dùng làm cách dự phòng cho {@link #processTextOwner}, vì cách này tốn
     * nhiều lần gọi UNO hơn (mỗi đoạn văn ít nhất 2 lần).
     * <p>
     * {@code ParaIsCharacterDistance} là thuộc tính của <b>đoạn văn</b>, và mỗi đoạn có thể
     * mang định dạng riêng, nên duyệt từng đoạn qua {@link XEnumerationAccess} và đặt trên
     * từng đoạn cho chắc chắn.
     *
     * @param text khối chữ của shape hoặc của ô bảng; {@code null} (shape không có chữ) thì bỏ qua
     */
    private int processText(XText text) throws Exception {
        XEnumerationAccess access = UnoRuntime.queryInterface(XEnumerationAccess.class, text);
        if (access == null) {
            return 0;
        }

        int count = 0;
        XEnumeration paragraphs = access.createEnumeration();
        while (paragraphs.hasMoreElements()) {
            count += disableSpacing(paragraphs.nextElement());
        }
        return count;
    }

    /**
     * Tắt autospace cho chữ trong mọi ô của bảng.
     * <p>
     * Model của bảng lấy qua thuộc tính {@code "Model"} của shape. Model này vừa là
     * {@link XColumnRowRange} (để biết số hàng, số cột), vừa là {@link XCellRange} (để lấy từng ô).
     * Mỗi ô được xử lý giống một shape chữ bằng {@link #processTextOwner}:
     * đặt thuộc tính một lần trên cả ô, nếu không được thì duyệt từng đoạn văn.
     *
     * @param shape shape loại {@value #TABLE_SHAPE}
     */
    private int processTable(XShape shape) throws Exception {
        XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, shape);
        Object model = props.getPropertyValue("Model");
        XCellRange cells = UnoRuntime.queryInterface(XCellRange.class, model);
        XColumnRowRange colRow = UnoRuntime.queryInterface(XColumnRowRange.class, model);
        if (cells == null || colRow == null) {
            return 0;
        }

        int count = 0;
        int columns = colRow.getColumns().getCount();
        int rows = colRow.getRows().getCount();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                // Lưu ý: getCellByPosition nhận (cột, hàng)
                count += processTextOwner(cells.getCellByPosition(c, r));
            }
        }
        return count;
    }

    // =====================================================================
    // Biểu đồ
    // =====================================================================

    /**
     * Xử lý đối tượng nhúng (OLE). Hiện chỉ xử lý biểu đồ; loại OLE khác
     * (công thức, bảng tính nhúng…) không phải {@link XChartDocument} nên được bỏ qua.
     * <p>
     * Mọi lỗi ở đây chỉ được ghi log cảnh báo rồi bỏ qua biểu đồ đó, để một biểu đồ
     * lạ hoặc hỏng không làm thất bại cả lần convert. Hậu quả xấu nhất là biểu đồ đó
     * vẫn còn khoảng hở như trước khi có filter.
     *
     * @param shape shape loại {@value #OLE2_SHAPE}
     */
    private int processOleObject(XShape shape) {
        try {
            XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, shape);
            XChartDocument chart = UnoRuntime.queryInterface(XChartDocument.class, props.getPropertyValue("Model"));
            return chart == null ? 0 : processChart(chart);
        } catch (Exception e) {
            log.warn("AsianLatinSpacingFilter: bỏ qua biểu đồ do lỗi", e);
            return 0;
        }
    }

    /**
     * Tắt autospace cho mọi thành phần có chữ của một biểu đồ.
     * <p>
     * Dùng chart API cũ ({@code com.sun.star.chart}) vì ở API này tiêu đề, chú thích,
     * trục, tên trục và nhãn dữ liệu đều là {@link XPropertySet} có sẵn thuộc tính
     * {@code ParaIsCharacterDistance} (đã kiểm chứng với LibreOffice 7.3).
     * <p>
     * Biểu đồ được khóa bằng {@link XModel#lockControllers()} trong lúc sửa, để
     * LibreOffice không vẽ lại biểu đồ sau mỗi lần đổi thuộc tính. Khi mở khóa, biểu đồ
     * được vẽ lại một lần với cài đặt mới trước khi xuất PDF.
     *
     * @param chart model của biểu đồ
     */
    private int processChart(XChartDocument chart) throws Exception {
        XModel model = UnoRuntime.queryInterface(XModel.class, chart);
        model.lockControllers();
        try {
            int count = 0;

            // Tiêu đề chính, tiêu đề phụ, chú thích (legend)
            count += disableSpacing(chart.getTitle());
            count += disableSpacing(chart.getSubTitle());
            count += disableSpacing(chart.getLegend());

            // Vùng vẽ: trục và nhãn dữ liệu
            XDiagram diagram = chart.getDiagram();
            if (diagram != null) {
                count += processAxes(diagram);
                count += processDataRows(diagram);
            }

            // Shape người dùng vẽ thêm trên biểu đồ (text box, ghi chú…)
            XDrawPageSupplier drawPageSupplier = UnoRuntime.queryInterface(XDrawPageSupplier.class, chart);
            if (drawPageSupplier != null) {
                count += processShapes(UnoRuntime.queryInterface(XShapes.class, drawPageSupplier.getDrawPage()));
            }
            return count;
        } finally {
            model.unlockControllers();
        }
    }

    /**
     * Tắt autospace cho các trục của biểu đồ và tên trục.
     * <ul>
     *   <li>Thuộc tính trên <b>trục</b> áp dụng cho nhãn trên trục
     *       (ví dụ tên danh mục "Excel出力" trên trục X).</li>
     *   <li>Thuộc tính trên <b>tên trục</b> áp dụng cho dòng chữ tên trục (ví dụ "API種類").</li>
     * </ul>
     * Mỗi trục được lấy qua một interface riêng: X/Y/Z, trục phụ của biểu đồ hai trục,
     * và tên trục phụ. Loại biểu đồ không hỗ trợ interface nào thì {@code queryInterface}
     * trả về {@code null} và phần đó được bỏ qua. Trục hoặc tên trục không tồn tại
     * cũng bị {@link #disableSpacing} bỏ qua.
     *
     * @param diagram vùng vẽ của biểu đồ
     */
    private int processAxes(XDiagram diagram) throws Exception {
        int count = 0;

        // Trục chính X / Y / Z và tên trục
        XAxisXSupplier x = UnoRuntime.queryInterface(XAxisXSupplier.class, diagram);
        if (x != null) {
            count += disableSpacing(x.getXAxis()) + disableSpacing(x.getXAxisTitle());
        }
        XAxisYSupplier y = UnoRuntime.queryInterface(XAxisYSupplier.class, diagram);
        if (y != null) {
            count += disableSpacing(y.getYAxis()) + disableSpacing(y.getYAxisTitle());
        }
        XAxisZSupplier z = UnoRuntime.queryInterface(XAxisZSupplier.class, diagram);
        if (z != null) {
            count += disableSpacing(z.getZAxis()) + disableSpacing(z.getZAxisTitle());
        }

        // Trục phụ (biểu đồ hai trục, ví dụ cột + đường)
        XTwoAxisXSupplier x2 = UnoRuntime.queryInterface(XTwoAxisXSupplier.class, diagram);
        if (x2 != null) {
            count += disableSpacing(x2.getSecondaryXAxis());
        }
        XTwoAxisYSupplier y2 = UnoRuntime.queryInterface(XTwoAxisYSupplier.class, diagram);
        if (y2 != null) {
            count += disableSpacing(y2.getSecondaryYAxis());
        }

        // Tên trục phụ
        XSecondAxisTitleSupplier secondTitles = UnoRuntime.queryInterface(XSecondAxisTitleSupplier.class, diagram);
        if (secondTitles != null) {
            count += disableSpacing(secondTitles.getSecondXAxisTitle())
                    + disableSpacing(secondTitles.getSecondYAxisTitle());
        }
        return count;
    }

    /**
     * Tắt autospace cho nhãn dữ liệu (chữ/số hiện trên cột, điểm, miếng bánh…)
     * của từng chuỗi số liệu (series).
     * <p>
     * Chart API cũ không có hàm trả về số series, nên đọc lần lượt
     * {@code getDataRowProperties(0, 1, 2…)} tới khi gặp {@link IndexOutOfBoundsException},
     * nghĩa là đã hết series.
     * <p>
     * Hạn chế: chỉ xử lý định dạng chung của cả series. Một điểm dữ liệu được định dạng
     * riêng ({@code getDataPointProperties}) thì không được xử lý.
     *
     * @param diagram vùng vẽ của biểu đồ
     */
    private int processDataRows(XDiagram diagram) throws Exception {
        int count = 0;
        for (int i = 0; ; i++) {
            XPropertySet row;
            try {
                row = diagram.getDataRowProperties(i);
            } catch (IndexOutOfBoundsException e) {
                break; // Hết series
            }
            count += disableSpacing(row);
        }
        return count;
    }

    // =====================================================================
    // Hàm tiện ích
    // =====================================================================

    /**
     * Đặt {@code ParaIsCharacterDistance = false} cho một đối tượng UNO bất kỳ.
     * Đây là chỗ duy nhất thực sự thay đổi thuộc tính; mọi hàm khác chỉ tìm đối tượng.
     * <p>
     * Để tiết kiệm lần gọi qua socket, hàm <b>đặt luôn</b> thuộc tính mà không hỏi trước
     * đối tượng có thuộc tính đó không: nếu không có, LibreOffice ném
     * {@link UnknownPropertyException} và hàm trả về 0. Trường hợp thành công (phổ biến nhất)
     * chỉ tốn 1 lần gọi thay vì 3.
     * <p>
     * Hàm an toàn với mọi đầu vào: {@code null}, đối tượng không phải {@link XPropertySet},
     * hoặc đối tượng không có thuộc tính này đều được bỏ qua và trả về 0.
     * Nhờ vậy nơi gọi không cần kiểm tra trước, kể cả khi biểu đồ không có tiêu đề
     * hay không có trục Z.
     *
     * @param element đoạn văn, tiêu đề, chú thích, trục… (có thể là {@code null})
     * @return 1 nếu đã tắt thành công, 0 nếu bỏ qua
     */
    private int disableSpacing(Object element) throws Exception {
        XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, element);
        if (props == null) {
            return 0;
        }
        try {
            props.setPropertyValue(PARA_IS_CHARACTER_DISTANCE, Boolean.FALSE);
            return 1;
        } catch (UnknownPropertyException e) {
            return 0;
        }
    }
}
