package gc.cp.jsj.support;

import gc.cp.jsj.attribution.AttributionRepository;

public final class MemoryAttributionStore implements AttributionRepository.Store {
    public String value = "";
    public int writes;
    public RuntimeException writeError;
    public RuntimeException readError;

    @Override public String read() {
        if (readError != null) throw readError;
        return value;
    }

    @Override public void write(String value) {
        if (writeError != null) throw writeError;
        this.value = value;
        writes++;
    }
}
