package com.nexus.tube;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.LruCache;
import android.util.Rational;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.*;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.ui.PlayerView;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.kiosk.KioskInfo;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.VideoStream;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import java.util.*;
import java.util.concurrent.*;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class MainActivity extends Activity {
    private final ExecutorService network=Executors.newFixedThreadPool(3), images=Executors.newFixedThreadPool(4);
    private final LruCache<String,android.graphics.Bitmap> thumbs=new LruCache<String,android.graphics.Bitmap>(12*1024*1024) {
        @Override protected int sizeOf(String key,android.graphics.Bitmap value){return value.getByteCount();}
    };
    private LinearLayout root, header, nav, content;
    private ScrollView scroll;
    private EditText search;
    private ExoPlayer player;
    private PlayerView playerView;
    private int generation=0;
    private String screen="home", currentQuery="", currentUrl="";
    private StreamInfo active;
    private final int BLACK=Color.BLACK, WHITE=Color.WHITE, GRAY=0xffaaaaaa, PANEL=0xff181818;
    private boolean full=false;
    private final List<JSONObject> history=new ArrayList<>(), saved=new ArrayList<>();
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BLACK); getWindow().setNavigationBarColor(BLACK);
        NewPipe.init(new TubeDownloader(),new Localization("pt","BR"),new ContentCountry("BR"));
        readList("history",history); readList("saved",saved);
        root=column(); root.setBackgroundColor(BLACK); setContentView(root);
        header=new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL); header.setPadding(dp(12),dp(6),dp(8),dp(6));
        root.addView(header,new LinearLayout.LayoutParams(-1,dp(58)));
        TextView logo=label("▶  Nexus Tube",20,WHITE,true); header.addView(logo,new LinearLayout.LayoutParams(0,-1,1)); logo.setGravity(Gravity.CENTER_VERTICAL); logo.setOnClickListener(v->home());
        action(header,"Buscar",()->showSearch()); action(header,"⋮",()->settings());
        scroll=new ScrollView(this); scroll.setFillViewport(true); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        content=column(); scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        nav=new LinearLayout(this); nav.setGravity(Gravity.CENTER); nav.setBackgroundColor(0xff101010); root.addView(nav,new LinearLayout.LayoutParams(-1,dp(64)));
        navItem("⌂","Início",()->home()); navItem("⌕","Buscar",()->showSearch()); navItem("♡","Favoritos",()->library(false)); navItem("◷","Histórico",()->library(true));
        home();
        Intent i=getIntent(); if(i!=null && i.getData()!=null) {Uri u=i.getData(); if(DomainPolicy.youtube(u.getHost())) watch(u.toString());}
    }
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l;}
    private TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color); if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private GradientDrawable bg(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
    private void action(LinearLayout row,String title,Runnable cb){TextView t=label(title,15,WHITE,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(12),0,dp(12),0);t.setMinHeight(dp(48));t.setOnClickListener(v->cb.run());row.addView(t,new LinearLayout.LayoutParams(-2,-2));}
    private void navItem(String icon,String title,Runnable cb){LinearLayout c=column();c.setGravity(Gravity.CENTER); TextView i=label(icon,23,WHITE,false),t=label(title,11,WHITE,false);i.setGravity(Gravity.CENTER);t.setGravity(Gravity.CENTER);c.addView(i);c.addView(t);c.setContentDescription(title);c.setOnClickListener(v->cb.run());nav.addView(c,new LinearLayout.LayoutParams(0,-1,1));}
    private void reset(String name){generation++;releasePlayer();full=false;getWindow().getDecorView().setSystemUiVisibility(0);screen=name;active=null;header.setVisibility(View.VISIBLE);nav.setVisibility(View.VISIBLE);content.removeAllViews();scroll.scrollTo(0,0);}
    private void title(String name){TextView t=label(name,20,WHITE,true);t.setPadding(dp(16),dp(14),dp(16),dp(12));content.addView(t);}
    private void message(String text,Runnable retry){LinearLayout c=column();c.setGravity(Gravity.CENTER);c.setPadding(dp(28),dp(64),dp(28),dp(24));TextView t=label(text,16,GRAY,false);t.setGravity(Gravity.CENTER);c.addView(t);if(retry!=null)action(c,"Tentar novamente",retry);content.addView(c);}
    private void loading(){ProgressBar p=new ProgressBar(this);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(38),dp(38));lp.gravity=Gravity.CENTER_HORIZONTAL;lp.topMargin=dp(48);content.addView(p,lp);}
    private void home(){reset("home");title("Em destaque"); loading();int g=generation;
        network.execute(()->{try {List<? extends InfoItem> a;
            try {a=KioskInfo.getInfo("https://www.youtube.com/feed/trending").getRelatedItems();}
            catch(Exception ignored){a=SearchInfo.getInfo(ServiceList.YouTube.getSearchExtractor("vídeos populares Brasil")).getRelatedItems();}
            List<? extends InfoItem> list=a;
            runOnUiThread(()->{if(g!=generation)return;content.removeAllViews();title("Em destaque");if(!items(list))message("Nenhum vídeo disponível agora.",this::home);});
        }catch(Exception e){fail(g,"Não foi possível carregar os vídeos.",this::home);}});
    }
    private void showSearch(){reset("search");title("Pesquisar");search=new EditText(this);search.setSingleLine(true);search.setTextColor(WHITE);search.setHintTextColor(GRAY);search.setHint("Pesquisar vídeos ou colar link");search.setText(currentQuery);search.setPadding(dp(14),0,dp(14),0);search.setBackground(bg(PANEL,22));search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        LinearLayout r=new LinearLayout(this);r.setPadding(dp(12),0,dp(8),dp(8));r.addView(search,new LinearLayout.LayoutParams(0,dp(48),1));action(r,"Buscar",()->submit());content.addView(r);search.setOnEditorActionListener((t,a,e)->{submit();return true;});search.requestFocus();
        ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(search,InputMethodManager.SHOW_IMPLICIT);
    }
    private void submit(){String q=search.getText().toString().trim();if(q.isEmpty())return;((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);Uri u=Uri.parse(q);if("https".equalsIgnoreCase(u.getScheme())&&DomainPolicy.youtube(u.getHost())){watch(q);return;}find(q);}
    private void find(String q){currentQuery=q;reset("results");title("Resultados: "+q);loading();int g=generation;
        network.execute(()->{try{List<InfoItem> a=SearchInfo.getInfo(ServiceList.YouTube.getSearchExtractor(q)).getRelatedItems();runOnUiThread(()->{if(g!=generation)return;content.removeAllViews();title("Resultados: "+q);if(!items(a))message("Nenhum vídeo encontrado.",null);});}catch(Exception e){fail(g,"Não foi possível pesquisar agora.",()->find(q));}});
    }
    private boolean items(List<? extends InfoItem> list){boolean any=false;if(list==null)return false;for(InfoItem i:list){if(i instanceof StreamInfoItem){StreamInfoItem s=(StreamInfoItem)i;card(s.getName(),s.getUploaderName(),s.getUrl(),first(s.getThumbnails()),s.getDuration(),s.getViewCount());any=true;}}return any;}
    private String first(List<Image> list){return list==null||list.isEmpty()?"":list.get(list.size()-1).getUrl();}
    private void card(String name,String author,String url,String img,long duration,long views){LinearLayout box=column();box.setPadding(0,0,0,dp(18));FrameLayout frame=new FrameLayout(this);ImageView pic=new ImageView(this);pic.setScaleType(ImageView.ScaleType.CENTER_CROP);pic.setBackgroundColor(PANEL);frame.addView(pic,new FrameLayout.LayoutParams(-1,-1));if(duration>0){TextView time=label(String.format(Locale.ROOT,"%d:%02d",duration/60,duration%60),12,WHITE,true);time.setPadding(dp(5),dp(2),dp(5),dp(2));time.setBackground(bg(0xdd000000,4));FrameLayout.LayoutParams tl=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);tl.setMargins(0,0,dp(8),dp(8));frame.addView(time,tl);}int height=Math.min(getResources().getDisplayMetrics().widthPixels*9/16,dp(260));box.addView(frame,new LinearLayout.LayoutParams(-1,height));image(pic,img);TextView n=label(name==null?"Vídeo":name,16,WHITE,true);n.setMaxLines(2);n.setPadding(dp(14),dp(10),dp(14),dp(3));box.addView(n);TextView a=label((author==null?"":author)+(views>=0?"  •  "+views+" visualizações":""),12,GRAY,false);a.setPadding(dp(14),0,dp(14),0);box.addView(a);box.setOnClickListener(v->watch(url));content.addView(box);}
    private void image(ImageView view,String url){if(url==null||!url.startsWith("https://"))return;android.graphics.Bitmap cached=thumbs.get(url);if(cached!=null){view.setImageBitmap(cached);return;}images.execute(()->{try{java.net.URLConnection c=new URL(url).openConnection();c.setConnectTimeout(7000);c.setReadTimeout(7000);try(java.io.InputStream in=c.getInputStream()){android.graphics.Bitmap b=BitmapFactory.decodeStream(in);if(b!=null){thumbs.put(url,b);runOnUiThread(()->view.setImageBitmap(b));}}}catch(Exception ignored){}});}
    private void watch(String url){if(url==null||url.isEmpty())return;reset("watch");currentUrl=url;loading();int g=generation;network.execute(()->{try{StreamInfo s=StreamInfo.getInfo(ServiceList.YouTube,url);runOnUiThread(()->{if(g!=generation)return;display(s);});}catch(Exception e){fail(g,"Não foi possível obter o vídeo. O serviço pode estar temporariamente indisponível.",()->watch(url));}});}
    private void display(StreamInfo s){active=s;content.removeAllViews();playerView=new PlayerView(this);playerView.setBackgroundColor(BLACK);playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);content.addView(playerView,new LinearLayout.LayoutParams(-1,getResources().getDisplayMetrics().widthPixels*9/16));player=new ExoPlayer.Builder(this).build();playerView.setPlayer(player);
        player.addListener(new Player.Listener(){@Override public void onPlayerError(PlaybackException e){if(!isFinishing())Toast.makeText(MainActivity.this,"Falha na reprodução. Tente outra qualidade.",Toast.LENGTH_LONG).show();}});
        TextView n=label(s.getName(),19,WHITE,true);n.setPadding(dp(14),dp(12),dp(14),dp(4));content.addView(n);
        TextView a=label(s.getUploaderName()+"  •  "+s.getViewCount()+" visualizações",13,GRAY,false);a.setPadding(dp(14),0,dp(14),dp(10));content.addView(a);
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER); action(r,"Salvar",()->{remember(saved,s);Toast.makeText(this,"Salvo nos favoritos",Toast.LENGTH_SHORT).show();});action(r,"Qualidade",()->quality(s));action(r,"Tela cheia",()->toggleFull());action(r,"Compartilhar",()->{Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,s.getUrl());startActivity(Intent.createChooser(i,"Compartilhar"));});HorizontalScrollView actions=new HorizontalScrollView(this);actions.setHorizontalScrollBarEnabled(false);actions.setFillViewport(true);actions.addView(r,new HorizontalScrollView.LayoutParams(-2,-2));content.addView(actions);remember(history,s);
        title("A seguir");items(s.getRelatedItems());play(s,null);
    }
    private List<VideoStream> choices(StreamInfo s){List<VideoStream> a=new ArrayList<>();for(VideoStream v:s.getVideoStreams())if(v.isUrl())a.add(v);for(VideoStream v:s.getVideoOnlyStreams())if(v.isUrl())a.add(v);a.sort((x,y)->Integer.compare(y.getHeight(),x.getHeight()));return a;}
    private AudioStream audio(StreamInfo s){AudioStream best=null;for(AudioStream a:s.getAudioStreams())if(a.isUrl()&&(best==null||(a.getFormat()==MediaFormat.M4A&&best.getFormat()!=MediaFormat.M4A)||(a.getFormat()==best.getFormat()&&a.getAverageBitrate()>best.getAverageBitrate())))best=a;return best;}
    private void play(StreamInfo s,VideoStream selected){try{VideoStream v=selected;List<VideoStream> a=choices(s);AudioStream au=audio(s);if(v==null){for(VideoStream x:a)if(x.getHeight()<=1080 && (!x.isVideoOnly()||au!=null)){v=x;break;}if(v==null&&!a.isEmpty())v=a.get(0);}
        long pos=player.getCurrentPosition();DefaultMediaSourceFactory f=new DefaultMediaSourceFactory(this);
        if(v!=null&&v.isVideoOnly()&&au!=null){player.setMediaSource(new MergingMediaSource(f.createMediaSource(MediaItem.fromUri(v.getContent())),f.createMediaSource(MediaItem.fromUri(au.getContent()))));}
        else if(v!=null&&!v.isVideoOnly())player.setMediaItem(MediaItem.fromUri(v.getContent()));
        else if(s.getHlsUrl()!=null&&!s.getHlsUrl().isEmpty())player.setMediaItem(new MediaItem.Builder().setUri(s.getHlsUrl()).setMimeType("application/x-mpegURL").build());
        else{Toast.makeText(this,"Nenhum formato compatível encontrado.",Toast.LENGTH_LONG).show();return;}player.prepare();if(pos>0)player.seekTo(pos);player.play();
        }catch(Exception e){Toast.makeText(this,"Formato indisponível.",Toast.LENGTH_LONG).show();}}
    private void quality(StreamInfo s){List<VideoStream> a=choices(s);if(a.isEmpty()){Toast.makeText(this,"Qualidade automática",Toast.LENGTH_SHORT).show();return;}String[] labels=new String[a.size()];for(int i=0;i<a.size();i++)labels[i]=a.get(i).getResolution()+(a.get(i).isVideoOnly()?" • adaptativo":"");new AlertDialog.Builder(this).setTitle("Qualidade do vídeo").setItems(labels,(d,w)->play(s,a.get(w))).show();}
    private void toggleFull(){if(playerView==null)return;full=!full;header.setVisibility(full?View.GONE:View.VISIBLE);nav.setVisibility(full?View.GONE:View.VISIBLE);for(int i=1;i<content.getChildCount();i++)content.getChildAt(i).setVisibility(full?View.GONE:View.VISIBLE);playerView.getLayoutParams().height=full?getResources().getDisplayMetrics().heightPixels:getResources().getDisplayMetrics().widthPixels*9/16;playerView.requestLayout();getWindow().getDecorView().setSystemUiVisibility(full?5894:0);}
    private void readList(String key,List<JSONObject> list){try{JSONArray a=new JSONArray(getPreferences(0).getString(key,"[]"));for(int i=0;i<a.length();i++)list.add(a.getJSONObject(i));}catch(Exception ignored){}}
    private void remember(List<JSONObject> list,StreamInfo s){try{for(int i=list.size()-1;i>=0;i--)if(list.get(i).optString("url").equals(s.getUrl()))list.remove(i);JSONObject j=new JSONObject();j.put("name",s.getName());j.put("author",s.getUploaderName());j.put("url",s.getUrl());j.put("img",first(s.getThumbnails()));j.put("duration",s.getDuration());j.put("views",s.getViewCount());list.add(0,j);while(list.size()>150)list.remove(list.size()-1);persist(list==history?"history":"saved",list);}catch(Exception ignored){}}
    private void persist(String key,List<JSONObject> list){JSONArray a=new JSONArray();for(JSONObject j:list)a.put(j);getPreferences(0).edit().putString(key,a.toString()).apply();}
    private void library(boolean h){reset(h?"history":"saved");title(h?"Histórico":"Favoritos");List<JSONObject> l=h?history:saved;if(l.isEmpty()){message(h?"Nenhum vídeo assistido.":"Nenhum vídeo salvo.",null);return;}action(content,"Limpar lista",()->new AlertDialog.Builder(this).setTitle("Limpar lista?").setNegativeButton("Cancelar",null).setPositiveButton("Limpar",(d,w)->{l.clear();persist(h?"history":"saved",l);library(h);}).show());for(JSONObject j:l)card(j.optString("name"),j.optString("author"),j.optString("url"),j.optString("img"),j.optLong("duration"),j.optLong("views",-1));}
    private void settings(){new AlertDialog.Builder(this).setTitle("Nexus Tube 1.1.0").setMessage("Cliente independente • Tema AMOLED • Histórico e favoritos locais.\nNão oferece login Google, comentários ou inscrições sincronizadas. Usa NewPipe Extractor (GPL-3.0).").setPositiveButton("OK",null).setNeutralButton("Código-fonte",(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/maurobarbosa515-sudo/Nexus-Tube")));}catch(Exception ignored){}}).show();}
    private void fail(int g,String text,Runnable retry){runOnUiThread(()->{if(g!=generation||isFinishing())return;content.removeAllViews();message(text,retry);});}
    private void releasePlayer(){if(playerView!=null){playerView.setPlayer(null);playerView=null;}if(player!=null){player.release();player=null;}}
    @Override public void onBackPressed(){if(full){toggleFull();return;}if("watch".equals(screen)&&!currentQuery.isEmpty()){find(currentQuery);return;}if(!"home".equals(screen)){home();return;}super.onBackPressed();}
    @Override protected void onUserLeaveHint(){super.onUserLeaveHint();if(player!=null&&player.isPlaying()&&full&&getPackageManager().hasSystemFeature("android.software.picture_in_picture")){try{enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(16,9)).build());}catch(Exception ignored){}}}
    @Override protected void onStop(){super.onStop();if(player!=null&&!isInPictureInPictureMode())player.pause();}
    @Override protected void onDestroy(){generation++;releasePlayer();network.shutdownNow();images.shutdownNow();super.onDestroy();}
}
