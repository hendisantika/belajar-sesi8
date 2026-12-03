package id.autochem.hacktiv8.journal.common;

/**
 * Created by IntelliJ IDEA.
 * Project : journal-service
 * User: hendisantika
 * Email: hendisantika@gmail.com
 * Telegram : @hendisantika34
 * Link : s.id/hendisantika
 * Date: 03/12/26
 * Time: 07.09
 */
/**
 * Pelanggaran aturan bisnis akuntansi (jurnal tidak balance, periode tertutup, dsb.) -> HTTP 422.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
