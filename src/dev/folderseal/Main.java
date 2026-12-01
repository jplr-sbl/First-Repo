package dev.folderseal;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Main extends Activity {
    private static final int NEW_KEY=1, LOAD_KEY=2, SOURCE=3, DEST=4, FILE=5;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private byte[] key;
    private Uri source, destination;
    private LinearLayout page;
    private TextView status, keyInfo, sourceInfo, destInfo;
    private final List<Button> buttons = new ArrayList<>();
    private boolean busy;
    private int copied;
    private int dp(int value) { return (int)(value * getResources().getDisplayMetrics().density + .5f); }
    private TextView label(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(0xff183540);
        t.setPadding(0,dp(7),0,dp(5)); page.addView(t); return t;
    }
    private void button(String title, Runnable action) {
        Button b = new Button(this); b.setText(title); b.setAllCaps(false);
        page.addView(b); buttons.add(b); b.setOnClickListener(v -> action.run());
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this); page.setOrientation(1);
        page.setPadding(dp(20),dp(24),dp(20),dp(24)); scroll.addView(page); setContentView(scroll);
        label("FolderSeal",32);
        label("Recovery key",20);
        keyInfo = label("Save the key separately from the encrypted copies. Anyone with both can read the files.",15);
        button("Create and save a new key", () -> pick(NEW_KEY));
        button("Open existing key", () -> pick(LOAD_KEY));
        sourceInfo = label("Source folder",20);
        button("Choose folder to encrypt", () -> pick(SOURCE));
        destInfo = label("Destination folder",20);
        button("Choose output folder", () -> pick(DEST));
        button("Encrypt folder and subfolders", () -> {
            if (ready(true)) runJob(() -> {
                copied = 0;
                Uri session = create(destination, Document.MIME_TYPE_DIR, "FolderSeal-" + UUID.randomUUID());
                walk(source, root(source), session);
                return "Finished. Encrypted " + copied + " files.";
            });
        });
        button("Restore one encrypted file", () -> { if (ready(false)) pick(FILE); });
        status = label("Choose local storage or an SD card for your folders.",15);
        File[] stale = getCacheDir().listFiles((dir,name) -> name.startsWith("restore-"));
        if (stale != null) for (File f : stale) f.delete();
    }
    private boolean ready(boolean folder) {
        String msg = key == null ? "Create or open your recovery key first." :
            destination == null ? "Choose an output folder first." :
            folder && source == null ? "Choose a source folder first." : null;
        if (msg == null && folder) {
            String a = DocumentsContract.getTreeDocumentId(source).toLowerCase(Locale.ROOT);
            String b = DocumentsContract.getTreeDocumentId(destination).toLowerCase(Locale.ROOT);
            if (a.equals(b) || a.startsWith(b + "/") || b.startsWith(a + "/"))
                msg = "Choose separate folders that are outside each other.";
        }
        if (msg != null) status.setText(msg);
        return msg == null;
    }
    private void pick(int code) {
        Intent i;
        if (code == SOURCE || code == DEST) i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        else {
            i = new Intent(code == NEW_KEY ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType(code == NEW_KEY ? "application/octet-stream" : "*/*");
            if (code == NEW_KEY) i.putExtra(Intent.EXTRA_TITLE,"FolderSeal-" + UUID.randomUUID() + ".key");
        }
        startActivityForResult(i,code);
    }
    private InputStream input(Uri file) throws IOException {
        InputStream s = getContentResolver().openInputStream(file);
        if (s == null) throw new IOException("Cannot open input"); return s;
    }
    private OutputStream output(Uri file) throws IOException {
        OutputStream s = getContentResolver().openOutputStream(file,"wt");
        if (s == null) throw new IOException("Cannot open output"); return s;
    }
    private byte[] readKey(Uri uri) throws IOException {
        try (DataInputStream in = new DataInputStream(input(uri))) {
            byte[] value = new byte[32]; in.readFully(value);
            if (in.read() != -1) throw new IOException("Expected a 32-byte FolderSeal key");
            return value;
        }
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (code == NEW_KEY || code == LOAD_KEY) {
            runJob(() -> {
                if (code == NEW_KEY) {
                    byte[] fresh = Seal.key();
                    try (OutputStream out = output(uri)) { out.write(fresh); }
                    if (!Arrays.equals(fresh,readKey(uri))) throw new IOException("Key file verification failed");
                    Arrays.fill(fresh,(byte)0);
                }
                byte[] loaded = readKey(uri);
                if (key != null) Arrays.fill(key,(byte)0);
                key = loaded;
                runOnUiThread(() -> keyInfo.setText("Key loaded for this session. Keep the key file safe."));
                return "Recovery key ready.";
            });
        } else if (code == FILE) {
            if (ready(false)) runJob(() -> { restore(uri); return "Restored one verified file to your output folder."; });
        } else {
            if (!"com.android.externalstorage.documents".equals(uri.getAuthority())) {
                status.setText("Select Internal storage or your SD card in the system picker."); return;
            }
            String id = DocumentsContract.getTreeDocumentId(uri);
            if (code == SOURCE) { source = uri; sourceInfo.setText("Source · " + id); }
            if (code == DEST) { destination = uri; destInfo.setText("Output · " + id); }
        }
    }
    private interface Job { String execute() throws Exception; }
    private void runJob(Job task) {
        if (busy) return;
        busy = true; for (Button b : buttons) b.setEnabled(false);
        status.setText("Working… Keep FolderSeal open.");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        worker.execute(() -> {
            String result;
            try { result = task.execute(); }
            catch (Exception e) {
                result = "Stopped. " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())
                    + ". Check the key, file, and available storage.";
            }
            String msg = result;
            runOnUiThread(() -> {
                busy = false; for (Button b : buttons) b.setEnabled(true);
                status.setText(msg); getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        });
    }
    @Override public void onBackPressed() { if (!busy) super.onBackPressed(); }
    private Uri root(Uri tree) { return DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree)); }
    private Uri create(Uri parent,String type,String name) throws IOException {
        if (DocumentsContract.isTreeUri(parent) && parent.getPathSegments().size()==2) parent = root(parent);
        Uri result = DocumentsContract.createDocument(getContentResolver(),parent,type,Seal.safeName(name));
        if (result == null) throw new IOException("Could not create output"); return result;
    }
    private void removePartial(Uri f,Exception cause) throws Exception {
        try {
            if (!DocumentsContract.deleteDocument(getContentResolver(),f)) throw new IOException("Delete failed");
        } catch (Exception cleanup) { throw new IOException("Incomplete output may remain in the destination",cause); }
    }
    private void walk(Uri tree,Uri directory,Uri dest) throws Exception {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(directory));
        String[] columns = {Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE};
        try (Cursor c = getContentResolver().query(children,columns,null,null,null)) {
            if (c == null) throw new IOException("Cannot list folder");
            while (c.moveToNext()) {
                String name = Seal.safeName(c.getString(1));
                Uri child = DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0));
                if (Document.MIME_TYPE_DIR.equals(c.getString(2))) {
                    walk(tree,child,create(dest,Document.MIME_TYPE_DIR,name));
                } else {
                    Uri copy = create(dest,"application/octet-stream",UUID.randomUUID()+".fseal");
                    try (InputStream in = input(child); OutputStream out = output(copy)) { Seal.encrypt(key,name,in,out); }
                    catch (Exception e) { removePartial(copy,e); throw e; }
                    int count = ++copied;
                    if (count == 1 || count % 10 == 0) runOnUiThread(() -> status.setText("Encrypted " + count + " files…"));
                }
            }
        }
    }
    private void restore(Uri encrypted) throws Exception {
        File stage = File.createTempFile("restore-",".tmp",getCacheDir());
        try {
            String name;
            try (InputStream in = input(encrypted); OutputStream tmp = new FileOutputStream(stage)) {
                name = Seal.decrypt(key,in,tmp);
            }
            Uri copy = create(destination,"application/octet-stream",name);
            try (OutputStream out = output(copy); InputStream tmp = new FileInputStream(stage)) { Seal.transfer(tmp,out); }
            catch (Exception e) { removePartial(copy,e); throw e; }
        } finally { stage.delete(); }
    }
}
