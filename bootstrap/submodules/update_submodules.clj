(require '[babashka.classpath :as classpath]
         '[babashka.fs :as fs]
         '[clojure.string :as str])

(def ^:private repo-root
  (-> *file* fs/parent fs/parent fs/parent fs/canonicalize str))

(classpath/add-classpath repo-root)
(require '[bootstrap.lib.common :as common]
         '[bootstrap.lib.progress :as progress])

(def ^:private usage
  "Usage: bb bootstrap/submodules/update_submodules.clj [--remote]")

(defn- parse-mode [args]
  (case (vec args)
    [] :pinned
    ["--remote"] :remote
    (["-h"] ["--help"]) (do (println usage) (System/exit 0))
    (common/usage-error! usage)))

(defn- update-command [mode]
  (-> ["git" "-C" repo-root "submodule" "--quiet" "update" "--init"]
      (cond-> (= :remote mode) (conj "--remote"))
      (conj "--recursive")))

(defn- update-vim-codex! [mode]
  (let [path ".vim/pack/bundles/start/vim-codex"
        git ["git" "-C" repo-root]
        ;; The preceding --init resolves the submodule URL into local Git config.
        url (:out (common/result (into git ["config" "--get" (str "submodule." path ".url")])))]
    (when-not (str/blank? url)
      (if (or (fs/exists? (fs/path repo-root path ".git"))
              (zero? (:exit (common/run! {:continue true :out :string :err :string
                                          :extra-env {"GIT_TERMINAL_PROMPT" "0"}}
                                         (into git ["-c" "credential.interactive=false" "ls-remote"
                                                    "--exit-code" (str/trim url) "HEAD"])))))
        (common/run! (into (update-command mode) ["--checkout" "--" path]))
        (common/warning "Skipped private Vim Codex plugin. Check GitHub access and rerun the submodule helper.")))))

(defn -main [& args]
  (let [mode (parse-mode args)
        remote? (= :remote mode)]
    (common/start-panel
     "VIM PLUGIN SUBMODULES"
     (if remote?
       "Updating from configured remotes"
       "Restoring repository-pinned revisions"))

    (common/info
     (if remote?
       "Updating submodules from configured remotes..."
       "Updating submodules to repository-pinned revisions..."))
    (common/run!
     ["git" "-C" repo-root "submodule" "--quiet" "sync" "--recursive"])
    (progress/report! 1 2)
    (common/run! (update-command mode))
    (update-vim-codex! mode)
    (progress/report! 2 2)

    (println)
    (common/success-panel
     "SUBMODULES COMPLETE"
     "Submodules are up to date.")))

(common/run-script! -main *command-line-args*)
