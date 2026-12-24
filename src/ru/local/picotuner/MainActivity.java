package ru.local.picotuner;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.*;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

public class MainActivity extends Activity {
    private File stateFile;
    private static final String W="persist.pvr.config.eyebuffer_width",H="persist.pvr.config.eyebuffer_height";
    private static final String OW="debug.sys.ovrport.fixedtexturewidth",OH="debug.sys.ovrport.fixedtextureheight";
    private WebView web;
    private static String q(String s){return "'"+s.replace("'","'\\''")+"'";}
    private static void pkg(String s)throws Exception{if(!s.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+"))throw new Exception("Некорректный пакет");}
    private static void size(int n)throws Exception{if(n!=0&&(n<1024||n>3072))throw new Exception("Разрешение: 1024–3072, либо 0 для исходного");}
    private static void value(String s)throws Exception{if(!s.matches("[0-9]{0,5}"))throw new Exception("Некорректное исходное значение");}
    private static String checked(String cmd)throws Exception{
        String marker="PT_EXIT_"+UUID.randomUUID().toString().replace("-","");
        String out=LocalAdb.shell("( "+cmd+" ); rc=$?; printf '\\n"+marker+"%s\\n' \"$rc\"");
        int i=out.lastIndexOf("\n"+marker);if(i<0||!out.substring(i+1+marker.length()).trim().equals("0"))throw new Exception("Команда не выполнена: "+out);
        return out.substring(0,i).trim();
    }
    private static void root()throws Exception{if(!checked("getprop ro.product.model").equals("A8110")||!checked("getprop ro.build.display.id").equals("5.9.9"))throw new Exception("Эта сборка предназначена для PICO 4 A8110 с прошивкой 5.9.9");String id=checked("id -u");if(!id.equals("0"))throw new Exception("Локальный ADB доступен, но root отсутствует. Подключите ПК для активации.");}
    private static String[] current()throws Exception{
        String[] keys={W,H,"persist.pvr.config.refresh_rate","sys.pvr.display.type",OW,OH};
        StringBuilder cmd=new StringBuilder();
        for(int i=0;i<keys.length;i++){if(i>0)cmd.append("; ");cmd.append("printf 'K").append(i).append("=%s\\n' \"$(getprop ").append(keys[i]).append(")\"");}
        String[] a={"","","","","",""};
        for(String line:checked(cmd.toString()).split("\n")){for(int i=0;i<a.length;i++)if(line.startsWith("K"+i+"="))a[i]=line.substring(3);}
        for(int i:new int[]{0,1,4,5})value(a[i]);return a;
    }
    private static void writeValues(String w,String h,String ow,String oh)throws Exception{
        value(w);value(h);value(ow);value(oh);
        checked("setprop "+W+" "+q(w)+" && setprop "+H+" "+q(h)+" && setprop "+OW+" "+q(ow)+" && setprop "+OH+" "+q(oh));
    }
    private static String[] written(String[] c){return new String[]{c[0],c[1],c[4],c[5]};}
    private static void restoreValues(String[] before)throws Exception{
        writeValues(before[0],before[1],before[4],before[5]);
        if(!Arrays.equals(written(current()),written(before)))throw new Exception("Значения после отката не совпали");
    }
    private JSONObject readState()throws Exception{
        if(stateFile.exists())try(FileInputStream in=new FileInputStream(stateFile)){
            JSONObject state=new JSONObject(new String(readAll(in),StandardCharsets.UTF_8));JSONObject original=state.getJSONObject("original");
            if(!original.has("ovr_width")||!original.has("ovr_height")){root();String[] now=current();if(!original.has("ovr_width"))original.put("ovr_width",now[4]);if(!original.has("ovr_height"))original.put("ovr_height",now[5]);writeState(state);}return state;
        }
        root();String[] a=current();JSONObject s=new JSONObject(),original=new JSONObject();original.put("width",a[0]);original.put("height",a[1]);original.put("ovr_width",a[4]);original.put("ovr_height",a[5]);s.put("original",original);
        try(InputStream in=getAssets().open("defaults.json")){s.put("profiles",new JSONObject(new String(readAll(in),StandardCharsets.UTF_8)));}writeState(s);return s;
    }
    private void writeState(JSONObject s)throws Exception{
        File tmp=new File(stateFile.getPath()+".new");try(FileOutputStream out=new FileOutputStream(tmp)){out.write(s.toString(2).getBytes(StandardCharsets.UTF_8));out.getFD().sync();}if(!tmp.renameTo(stateFile))throw new IOException("Не удалось сохранить профили");
    }
    private static byte[] readAll(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toByteArray();}
    private JSONArray apps()throws Exception{
        PackageManager pm=getPackageManager();ArrayList<JSONObject> list=new ArrayList<>();
        for(ApplicationInfo ai:pm.getInstalledApplications(0)){
            if(ai.packageName.equals(getPackageName()))continue;
            Intent launch=pm.getLaunchIntentForPackage(ai.packageName);if(launch==null)continue;
            JSONObject a=new JSONObject();a.put("package",ai.packageName);a.put("name",pm.getApplicationLabel(ai).toString());a.put("system",(ai.flags&ApplicationInfo.FLAG_SYSTEM)!=0);list.add(a);
        }
        Collections.sort(list,(a,b)->a.optString("name").compareToIgnoreCase(b.optString("name")));JSONArray result=new JSONArray(list);
        File f=new File(stateFile.getParentFile(),"catalog.json");try(FileOutputStream out=new FileOutputStream(f)){out.write(result.toString().getBytes(StandardCharsets.UTF_8));}return result;
    }
    private void apply(JSONObject s,int resolution)throws Exception{
        size(resolution);root();String[] before=current();JSONObject orig=s.getJSONObject("original");
        String[] target=new String[4];String[] fields={"width","height","ovr_width","ovr_height"};
        for(int i=0;i<4;i++)target[i]=resolution==0?orig.optString(fields[i],""):""+resolution;
        try{writeValues(target[0],target[1],target[2],target[3]);if(!Arrays.equals(written(current()),target))throw new Exception("Система не сохранила разрешение PICO/OVR");}
        catch(Exception e){try{restoreValues(before);}catch(Exception rollback){throw new Exception(e.getMessage()+"; откат не удался: "+rollback.getMessage());}throw e;}
    }
    private JSONObject measure(String p)throws Exception{
        pkg(p);JSONObject result=new JSONObject();result.put("available",false);
        String ids=checked("pidof "+q(p)+" || true");String pid=ids.split("\\s+")[0];
        if(!pid.matches("[0-9]+")){result.put("reason","Приложение сейчас не запущено");return result;}
        String log=checked("logcat -d -v threadtime --pid="+pid+" -t 12000");
        Pattern swap=Pattern.compile("oxr_create_swapchain\\(\\).*?width:(\\d+).*?height:(\\d+).*?arraySize:(\\d+)");
        for(String line:log.split("\n")){Matcher m=swap.matcher(line);if(m.find()&&Integer.parseInt(m.group(1))>=256&&Integer.parseInt(m.group(2))>=256){result.put("available",true);result.put("width",Integer.parseInt(m.group(1)));result.put("height",Integer.parseInt(m.group(2)));String[] parts=line.trim().split("\\s+");result.put("time",parts.length>1?parts[0]+" "+parts[1]:"");}}
        result.put("pid",Integer.parseInt(pid));result.put("package",p);if(!result.getBoolean("available"))result.put("reason","В доступных логах нет размера Eye Buffer. Дождитесь загрузки игры и повторите проверку.");return result;
    }
    public class Bridge {
        @JavascriptInterface public synchronized String call(String json){
            JSONObject result=new JSONObject();try{JSONObject req=new JSONObject(json);String action=req.getString("action");
                if(action.equals("status")){
                    root();JSONObject s=readState();String[] c=current();result.put("state",s);result.put("apps",apps());result.put("device","PICO 4 · "+checked("getprop ro.build.display.id"));result.put("current",new JSONArray(Arrays.asList(c)));result.put("connected",true);
                }else if(action.equals("measure")){result.put("measurement",measure(req.getString("package")));
                }else if(action.equals("save")){
                    String p=req.getString("package");pkg(p);int n=req.getInt("resolution");size(n);JSONObject s=readState();s.getJSONObject("profiles").put(p,n);writeState(s);
                }else if(action.equals("launch")){
                    String p=req.getString("package");pkg(p);int n=req.getInt("resolution");size(n);root();JSONObject s=readState();
                    Intent launch=getPackageManager().getLaunchIntentForPackage(p);if(launch==null)throw new Exception("Приложение не имеет доступной точки запуска");
                    String component=launch.getComponent().flattenToString();String[] before=current();
                    checked("am force-stop "+q(p));apply(s,n);
                    try{String out=checked("am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "+q(component));if(out.contains("Error:")||!out.contains("Status: ok"))throw new Exception(out);}
                    catch(Exception e){restoreValues(before);throw e;}
                    s.getJSONObject("profiles").put(p,n);writeState(s);
                }else if(action.equals("restore")){apply(readState(),0);}
                else if(action.equals("install")||action.equals("activate")){throw new Exception("Этот шаг выполняется в версии для ПК.");}
                else throw new Exception("Неизвестная команда");
                result.put("ok",true);
            }catch(Exception e){try{result.put("ok",false);String msg=e.getMessage();result.put("error",msg==null?e.toString():msg);android.util.Log.e("PicoTuner",e.toString());}catch(Exception ignored){}}
            return result.toString();
        }
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);try{
        stateFile=new File(getExternalFilesDir(null),"state.json");web=new WebView(this);web.setBackgroundColor(0xff101726);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.getSettings().setDomStorageEnabled(false);web.addJavascriptInterface(new Bridge(),"PicoNative");
        web.setWebChromeClient(new WebChromeClient());web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}});setContentView(web);
        try(InputStream in=getAssets().open("index.html")){web.loadDataWithBaseURL("https://pico.local/",new String(readAll(in),StandardCharsets.UTF_8),"text/html","UTF-8",null);}
        android.util.Log.i("PicoTuner","Started");
    }catch(Exception e){android.widget.TextView t=new android.widget.TextView(this);t.setText(e.toString());setContentView(t);}}
    @Override protected void onResume(){super.onResume();if(web!=null)web.evaluateJavascript("if(typeof refresh===\"function\")refresh();",null);}
    @Override public void onBackPressed(){new AlertDialog.Builder(this).setMessage("Закрыть PICO Tuner? Разрешение остаётся глобальным до следующего профиля или восстановления.").setPositiveButton("Закрыть",(d,w)->finish()).setNegativeButton("Остаться",null).show();}
}
