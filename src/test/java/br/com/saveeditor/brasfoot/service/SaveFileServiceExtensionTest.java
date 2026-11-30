package br.com.saveeditor.brasfoot.service;

import br.com.saveeditor.brasfoot.application.ports.out.BrasfootGameLibraryPort;
import br.com.saveeditor.brasfoot.domain.NavegacaoState;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SaveFileServiceExtensionTest {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void preservesBytesFollowingBothKryoRootsDuringEditing(boolean gzip) {
        BrasfootGameLibraryPort library = mock(BrasfootGameLibraryPort.class);
        when(library.getClassLoader()).thenReturn(getClass().getClassLoader());
        SaveFileService service = new SaveFileService(library, new BrasfootSaveCompatibility());
        byte[] expected = {4, 32, 0, 26, 1};
        NavegacaoState source = new NavegacaoState("career", "aux", "live", gzip, expected);
        NavegacaoState restored = service.restoreFromSnapshot(service.createSnapshot(source), "edited");

        assertEquals("career", restored.getObjetoRaiz());
        assertEquals("aux", restored.getDataAfQ());
        assertEquals(gzip, restored.isCompressedSave());
        assertArrayEquals(expected, restored.getSaveExtensions());
        assertArrayEquals(expected, service.restoreFromSnapshot(service.createSnapshot(restored), "verify").getSaveExtensions());
    }
}
