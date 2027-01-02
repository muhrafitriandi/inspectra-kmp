import java.util.Set;
import okhttp3.OkHttpClient;

import static io.github.muhrafitriandi.inspectra.okhttp.InspectKt.inspect;

class FromJava {
    OkHttpClient client = inspect(new OkHttpClient.Builder()).build();
    OkHttpClient withNames = inspect(new OkHttpClient.Builder(), Set.of("X-Client-Id")).build();
}
