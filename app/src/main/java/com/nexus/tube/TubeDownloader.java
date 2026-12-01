package com.nexus.tube;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;

final class TubeDownloader extends Downloader {
    private final OkHttpClient client = new OkHttpClient.Builder().connectTimeout(15,TimeUnit.SECONDS).readTimeout(25,TimeUnit.SECONDS).build();
    @Override public Response execute(Request req) throws IOException, ReCaptchaException {
        okhttp3.Request.Builder b = new okhttp3.Request.Builder().url(req.url())
            .header("User-Agent","Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36");
        for (Map.Entry<String,List<String>> h:req.headers().entrySet()) {
            b.removeHeader(h.getKey());
            for(String v:h.getValue()) b.addHeader(h.getKey(),v);
        }
        byte[] data=req.dataToSend();
        RequestBody body=data==null ? null : RequestBody.create(data,null);
        if(body==null && ("POST".equals(req.httpMethod()) || "PUT".equals(req.httpMethod()) || "PATCH".equals(req.httpMethod()))) body=RequestBody.create(new byte[0],null);
        try(okhttp3.Response r=client.newCall(b.method(req.httpMethod(),body).build()).execute()) {
            if(r.code()==429) throw new ReCaptchaException("Limite de solicitações",req.url());
            return new Response(r.code(),r.message(),r.headers().toMultimap(),r.body()==null?"":r.body().string(),r.request().url().toString());
        }
    }
}
