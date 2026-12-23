import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/** Sends each recorded request to a service and compares the answers: java Cases service.Class cases.tsv */
public final class Cases {

    public static void main(String[] args) throws Exception {
        var answer = Class.forName(args[0]).getMethod("answer", List.class);
        int wrong = 0;
        int all = 0;
        for (String line : Files.readAllLines(Path.of(args[1]))) {
            List<String> fields = Arrays.asList(line.split("\t"));
            List<String> request = fields.subList(0, fields.size() - 1);
            String wanted = fields.get(fields.size() - 1);
            String got;
            try {
                got = (String) answer.invoke(null, request);
            } catch (java.lang.reflect.InvocationTargetException thrown) {
                got = "failed: " + thrown.getCause();
            }
            all++;
            if (!got.equals(wanted)) {
                wrong++;
                System.out.println("  " + String.join(", ", request) + ": should be " + wanted + ", was " + got);
            }
        }
        System.out.println(all - wrong + " of " + all + " right");
        System.exit(wrong == 0 ? 0 : 1);
    }
}
