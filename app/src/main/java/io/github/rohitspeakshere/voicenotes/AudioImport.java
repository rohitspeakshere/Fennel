package io.github.rohitspeakshere.voicenotes;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.net.Uri;
import android.os.SystemClock;

import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Decode one user-selected document. Never open an arbitrary URL or retain a URI grant. */
final class AudioImport {
    static File read(Context context, Notes notes, Uri uri, BooleanSupplier cancel,
                     IntConsumer progress) throws IOException {
        if (uri == null || !"content".equals(uri.getScheme())) throw new IOException("No document");
        if (new android.os.StatFs(notes.folder.getPath()).getAvailableBytes() < 110L * 1024 * 1024) throw new IOException("Low storage");
        File pending = new File(notes.folder, "import-" + System.currentTimeMillis() + ".pending");
        File part = new File(pending.getPath().replace(".pending", ".part"));
        MediaExtractor extractor = new MediaExtractor();
        try {
            try (AssetFileDescriptor file = context.getContentResolver().openAssetFileDescriptor(uri, "r");
                 OutputStream wav = new BufferedOutputStream(new FileOutputStream(pending), 65536)) {
                if (file == null) throw new IOException("Missing document");
                extractor.setDataSource(file);
                int track = 0;
                while (track < extractor.getTrackCount()
                        && !extractor.getTrackFormat(track).getString(MediaFormat.KEY_MIME, "").startsWith("audio/"))
                    track++;
                if (track == extractor.getTrackCount()) throw new IOException("No audio");
                extractor.selectTrack(track);
                MediaFormat input = extractor.getTrackFormat(track);
                long duration = input.getLong(MediaFormat.KEY_DURATION, -1);
                if (duration > 10_800_000_000L) throw new IOException("Too long");
                wav.write(new byte[Notes.HEADER]);
                MediaCodec decoder = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME));
                try {
                    decoder.configure(input, null, null, 0);
                    decoder.start();
                    decode(extractor, decoder, duration, wav, notes.folder, cancel, progress);
                } finally { decoder.release(); }
            }
            if (cancel.getAsBoolean()) return null;
            Files.move(pending.toPath(), part.toPath());
            return Notes.finish(part);
        } finally {
            extractor.release();
            Files.deleteIfExists(pending.toPath());
        }
    }

    private static void decode(MediaExtractor src, MediaCodec codec, long duration, OutputStream out,
                               File folder, BooleanSupplier cancel, IntConsumer progress) throws IOException {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean end = false;
        Pcm pcm = null;
        long lastOutput = SystemClock.elapsedRealtime(), nextCheck = 0;
        while (!cancel.getAsBoolean()) {
            if (SystemClock.elapsedRealtime() - lastOutput > 15000) throw new IOException("Decoder stalled");
            if (!end) {
                int i = codec.dequeueInputBuffer(10000);
                if (i >= 0) {
                    ByteBuffer buffer = codec.getInputBuffer(i);
                    if (buffer == null || src.getSampleSize() > buffer.capacity()) throw new IOException("Bad frame");
                    int n = src.readSampleData(buffer, 0);
                    if (n < 0) {
                        codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        end = true;
                    } else {
                        codec.queueInputBuffer(i, 0, n, src.getSampleTime(), 0);
                        src.advance();
                    }
                }
            }
            int index = codec.dequeueOutputBuffer(info, 10000);
            if (index < 0) continue;
            try {
                if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    MediaFormat f = codec.getOutputFormat(index);
                    int rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    int channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    int encoding = f.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
                    if (encoding != AudioFormat.ENCODING_PCM_16BIT) throw new IOException("Unsupported samples");
                    if (pcm == null) pcm = new Pcm(rate, channels);
                    if (rate != pcm.rate || channels != pcm.channels) throw new IOException("Format changed");
                    if (pcm.written >= nextCheck) {
                        if (new android.os.StatFs(folder.getPath()).getAvailableBytes() < 48L * 1024 * 1024) throw new IOException("Low storage");
                        nextCheck = pcm.written + 1048576;
                    }
                    ByteBuffer buffer = codec.getOutputBuffer(index);
                    if (buffer == null) throw new IOException("Missing samples");
                    buffer.position(info.offset).limit(info.offset + info.size);
                    pcm.write(buffer.order(ByteOrder.LITTLE_ENDIAN), out);
                    lastOutput = SystemClock.elapsedRealtime();
                    if (duration > 0) progress.accept((int)Math.min(99, Math.max(0, 100.0 * info.presentationTimeUs / duration)));
                }
            } finally { codec.releaseOutputBuffer(index, false); }
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
        }
    }

    /** Average PCM16 channels and integrate each 16 kHz interval across decoder buffers. */
    static final class Pcm {
        final int rate, channels;
        int filled;
        long weighted, written;
        Pcm(int rate, int channels) throws IOException {
            if (rate < 8000 || rate > 192000 || channels < 1 || channels > 8)
                throw new IOException("Unsupported audio");
            this.rate = rate;
            this.channels = channels;
        }
        void write(ByteBuffer data, OutputStream out) throws IOException {
            if (data.remaining() % (channels * 2) != 0) throw new IOException("Truncated frame");
            while (data.hasRemaining()) {
                int sum = 0;
                for (int c = 0; c < channels; c++) sum += data.getShort();
                int left = Notes.RATE;
                while (left > 0) {
                    int portion = Math.min(left, rate - filled);
                    weighted += (long)sum * portion;
                    left -= portion;
                    filled += portion;
                    if (filled == rate) {
                        int value = (int)(weighted / (channels * rate));
                        if (written + 2 > Notes.LIMIT) throw new IOException("Too long");
                        out.write(value & 255);
                        out.write((value >>> 8) & 255);
                        written += 2;
                        filled = 0;
                        weighted = 0;
                    }
                }
            }
        }
    }
}
