package mx.unam.csv;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Finds record boundaries in a comma-delimited UTF-8 CSV without decoding fields. */
final class CsvRecordReader implements AutoCloseable {
    private enum Field { START, UNQUOTED, QUOTED, AFTER_QUOTE }

    private final InputStream input;
    private final byte[] buffer = new byte[64 * 1024];
    private int position;
    private int limit;
    private boolean eof;

    CsvRecordReader(Path file) throws IOException {
        input = Files.newInputStream(file);
    }

    boolean hasNext() throws IOException {
        if (position == limit && !eof) {
            int read = input.read(buffer);
            eof = read == -1;
            position = 0;
            limit = eof ? 0 : read;
        }
        return position < limit;
    }

    // Returns the record's length in bytes, including its terminator, or -1 at EOF.
    // When copying, write slices of the input buffer rather than buffering a whole record.
    long readRecord(OutputStream copyTo) throws IOException {
        if (!hasNext()) {
            return -1;
        }

        long length = 0;
        Field field = Field.START;
        do {
            int start = position;
            while (position < limit) {
                byte next = buffer[position++];
                if (field != Field.QUOTED && (next == '\n' || next == '\r')) {
                    length += copySlice(copyTo, start);
                    if (next == '\r' && hasNext() && buffer[position] == '\n') {
                        if (copyTo != null) {
                            copyTo.write('\n');
                        }
                        position++;
                        length++;
                    }
                    return length;
                }

                switch (field) {
                    case START -> field = next == '"' ? Field.QUOTED
                            : next == ',' ? Field.START : Field.UNQUOTED;
                    case UNQUOTED -> {
                        if (next == ',') {
                            field = Field.START;
                        } else if (next == '"') {
                            throw new IOException("Comilla en un campo no entrecomillado");
                        }
                    }
                    case QUOTED -> {
                        if (next == '"') {
                            field = Field.AFTER_QUOTE;
                        }
                    }
                    case AFTER_QUOTE -> {
                        if (next == '"') {
                            field = Field.QUOTED;
                        } else if (next == ',') {
                            field = Field.START;
                        } else {
                            throw new IOException("Carácter inesperado después de cerrar un campo entrecomillado");
                        }
                    }
                }
            }
            length += copySlice(copyTo, start);
        } while (hasNext());

        if (field == Field.QUOTED) {
            throw new IOException("El CSV termina con un campo entrecomillado sin cerrar");
        }
        return length;
    }

    private int copySlice(OutputStream destination, int start) throws IOException {
        int length = position - start;
        if (destination != null) {
            destination.write(buffer, start, length);
        }
        return length;
    }

    @Override
    public void close() throws IOException {
        input.close();
    }
}
