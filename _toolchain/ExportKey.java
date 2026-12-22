import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;

/**
 * 把 PKCS12 密钥库里的私钥导出成 PKCS#8 DER、证书导出成 X.509 DER。
 * 原因：安卓的 BC provider 不完整支持 PKCS12 的 MAC/PKCS12Key，
 * KeyStore.getKey() 会抛 InvalidKeyException("No installed provider supports this key")。
 * 改成 DER + KeyFactory / CertificateFactory 后就不依赖 provider 的 PKCS12 实现了。
 */
public class ExportKey {
    public static void main(String[] args) throws Exception {
        char[] pass = (args.length > 3 ? args[3] : "iconpack").toCharArray();
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream is = new FileInputStream(args[0])) {
            ks.load(is, pass);
        }
        String alias = ks.aliases().nextElement();
        PrivateKey key = (PrivateKey) ks.getKey(alias, pass);
        X509Certificate cert = (X509Certificate) ks.getCertificate(alias);
        try (FileOutputStream o = new FileOutputStream(args[1])) {
            o.write(key.getEncoded());
        }
        try (FileOutputStream o = new FileOutputStream(args[2])) {
            o.write(cert.getEncoded());
        }
        System.out.println("alias      = " + alias);
        System.out.println("privateKey = " + key.getAlgorithm() + " / " + key.getFormat()
                + " / " + key.getEncoded().length + " bytes");
        System.out.println("cert       = " + cert.getSubjectX500Principal()
                + " / " + cert.getEncoded().length + " bytes");
    }
}
