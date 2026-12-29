package org.n52.sta.data.vanilla.service;

import org.junit.jupiter.api.Test;
import org.n52.series.db.beans.PlatformEntity;
import org.n52.series.db.beans.sta.HistoricalLocationEntity;
import org.n52.series.db.beans.sta.LocationEntity;
import org.n52.sta.data.vanilla.MutexFactory;
import org.n52.sta.data.vanilla.repositories.HistoricalLocationRepository;
import org.n52.sta.data.vanilla.repositories.LocationRepository;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeleteLocationTest {

    private static class StubThingService extends ThingService {
        StubThingService() {
            super(null, null, null);
        }

        @Override protected PlatformEntity save(PlatformEntity entity) {
            return entity;
        }
    }

    private static class StubHistoricalLocationService extends HistoricalLocationService {
        StubHistoricalLocationService(HistoricalLocationRepository repo) {
            super(repo, null, null);
        }

        @Override protected HistoricalLocationEntity save(HistoricalLocationEntity entity) {
            return entity;
        }
    }

    private static class StubLocationService extends LocationService {
        StubLocationService(LocationRepository repo) {
            super(false, repo, null, null, null);
        }

        @Override protected LocationEntity save(LocationEntity entity) {
            return entity;
        }
    }

    private static void injectLock(Object service) throws Exception {
        Field lock = AbstractSensorThingsEntityServiceImpl.class.getDeclaredField("lock");
        lock.setAccessible(true);
        lock.set(service, new MutexFactory());
    }

    private static EntityServiceRepository serviceRepository(ThingService thing,
                                                               HistoricalLocationService hl,
                                                               LocationService loc) {
        return new EntityServiceRepository() {
            @Override AbstractSensorThingsEntityServiceImpl getEntityServiceRaw(EntityTypes type) {
                switch (type) {
                    case Thing:
                        return thing;
                    case HistoricalLocation:
                        return hl;
                    case Location:
                        return loc;
                    default:
                        return null;
                }
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static <T> T repository(Class<T> type, Object entity) {
        return (T) Proxy.newProxyInstance(DeleteLocationTest.class.getClassLoader(),
                                          new Class<?>[] {type},
                                          (proxy, method, args) -> {
                                              switch (method.getName()) {
                                                  case "existsByStaIdentifier":
                                                      return true;
                                                  case "findByStaIdentifier":
                                                      return Optional.of(entity);
                                                  default:
                                                      return null;
                                              }
                                          });
    }

    @Test
    void deletingOneLocationKeepsOtherLocationsOfThing() throws Exception {
        LocationEntity deleted = new LocationEntity();
        deleted.setId(1L);
        deleted.setStaIdentifier("1");
        LocationEntity kept = new LocationEntity();
        kept.setId(2L);
        kept.setStaIdentifier("2");
        PlatformEntity thing = new PlatformEntity();
        thing.setLocations(new HashSet<>(Arrays.asList(deleted, kept)));
        thing.setHistoricalLocations(new HashSet<>());
        deleted.setThings(new HashSet<>(Collections.singletonList(thing)));
        deleted.setHistoricalLocations(new HashSet<>());

        LocationService service = new StubLocationService(repository(LocationRepository.class, deleted));
        injectLock(service);
        service.setServiceRepository(serviceRepository(new StubThingService(),
                                                       new StubHistoricalLocationService(null),
                                                       service));

        service.delete("1");

        assertEquals(Collections.singleton(kept), thing.getLocations());
    }

    @Test
    void deletingOneHistoricalLocationKeepsOthersOfThing() throws Exception {
        HistoricalLocationEntity deleted = new HistoricalLocationEntity();
        deleted.setId(1L);
        deleted.setStaIdentifier("1");
        HistoricalLocationEntity kept = new HistoricalLocationEntity();
        kept.setId(2L);
        kept.setStaIdentifier("2");
        PlatformEntity thing = new PlatformEntity();
        thing.setHistoricalLocations(new HashSet<>(Arrays.asList(deleted, kept)));
        deleted.setThing(thing);
        deleted.setLocations(new HashSet<>());

        HistoricalLocationService service =
            new StubHistoricalLocationService(repository(HistoricalLocationRepository.class, deleted));
        injectLock(service);
        service.setServiceRepository(serviceRepository(new StubThingService(), service, null));

        service.delete("1");

        assertTrue(thing.getHistoricalLocations() != null);
        assertEquals(Collections.singleton(kept), thing.getHistoricalLocations());
    }
}
