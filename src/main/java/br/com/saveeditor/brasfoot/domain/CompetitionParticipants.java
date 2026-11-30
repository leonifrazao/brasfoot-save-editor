package br.com.saveeditor.brasfoot.domain;

import java.util.List;

public record CompetitionParticipants(String id, String profileKey, String name, int year, boolean cup,
                                      int selectedDivision, List<Division> divisions, List<Club> clubs) {
    public record Division(int id, String name, int currentSize, List<Integer> sizes, int formatDates) {
        public Division(int id, String name, int currentSize, List<Integer> sizes) {
            this(id, name, currentSize, sizes, -1);
        }
    }

    public record Club(int id, String name, int division, boolean entered, boolean protectedClub) {}
}
