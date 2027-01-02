package zy.stb.config;

import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.Objects;

/**
 * 单个配置节（{@code ConfigSection<T>}）：负责读取、默认值、加载时清洗（sanitizer）与写回。
 *
 * <p>每个节在进程内只保留一份共享的可变实例，配置字段读取点直接读实例字段。
 * 首次 {@link #get()} 时从 {@link ConfigStore} 读入；节缺失时用默认值工厂创建；随后调用
 * sanitizer 钩子做"加载即清洗"（例如把非法数值钳到合法范围、用预设覆盖旧值）。
 * sanitizer 只在首次加载时执行一次，之后每次 {@link #get()} 返回同一个共享实例。</p>
 *
 * <p>{@link #save()} 立即写入整份配置文件；{@link #saveLater()} 走 400ms 延迟合并窗口，
 * 记录的是实例引用，窗口结束后才序列化最新状态。</p>
 *
 * @param <T> 配置数据类型（可变 POJO，字段名即 JSON 字段名）
 */
public final class ConfigSection<T> {
	private final ConfigStore store;
	private final String name;
	private final Class<T> type;
	private final Supplier<T> defaults;
	private final UnaryOperator<T> sanitizer;
	private T instance;

	/** 创建不带清洗钩子的配置节。 */
	public ConfigSection(ConfigStore store, String name, Class<T> type, Supplier<T> defaults) {
		this(store, name, type, defaults, UnaryOperator.identity());
	}

	/**
	 * 创建配置节。
	 *
	 * @param store     所属配置仓库
	 * @param name      节名（JSON 顶层键）
	 * @param type      配置数据类型
	 * @param defaults  节缺失或解析失败时使用的默认值工厂
	 * @param sanitizer 加载后清洗钩子（可原地修改并返回同一实例）
	 */
	public ConfigSection(ConfigStore store, String name, Class<T> type, Supplier<T> defaults,
			UnaryOperator<T> sanitizer) {
		this.store = Objects.requireNonNull(store, "store");
		this.name = Objects.requireNonNull(name, "name");
		this.type = Objects.requireNonNull(type, "type");
		this.defaults = Objects.requireNonNull(defaults, "defaults");
		this.sanitizer = Objects.requireNonNull(sanitizer, "sanitizer");
		store.register(this);
	}

	/** 当前共享配置实例（首次调用时加载并清洗）。 */
	public T get() {
		if (instance == null) {
			T loaded = store.load(name, type);
			if (loaded == null) {
				loaded = defaults.get();
			}
			instance = sanitizer.apply(loaded);
		}
		return instance;
	}

	/** 立即保存当前实例到配置文件。 */
	public void save() {
		store.save(name, get());
	}

	/** 延迟保存（400ms 合并窗口，记录实例引用）。 */
	public void saveLater() {
		store.saveLater(name, get());
	}

	/** 丢弃进程内缓存实例，下次 {@link #get()} 重新从仓库读取并清洗（由 {@link ConfigStore#reload()} 调用）。 */
	public void invalidate() {
		instance = null;
	}
}
